package com.practice.goodmeet.modules.recording.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.recording.domain.Recording;
import com.practice.goodmeet.modules.recording.domain.RecordingRepository;
import com.practice.goodmeet.modules.recording.domain.RecordingStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RecordingServiceTest {

  private static final Instant STARTED = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant NOW = Instant.parse("2026-01-01T01:00:00Z");
  private static final String CODE = "gm-abcd-efgh";
  private static final String PUBLIC_BASE = "https://pub.r2.dev/";

  private final RecordingRepository recordingRepository = mock(RecordingRepository.class);
  private final EgressGateway egressGateway = mock(EgressGateway.class);
  private final RecordingStorage recordingStorage = mock(RecordingStorage.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);

  private final RecordingService service =
      new RecordingService(
          recordingRepository,
          egressGateway,
          recordingStorage,
          meetingLookup,
          participantDirectory,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID hostId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final MeetingInfo meeting =
      new MeetingInfo(
          UUID.randomUUID(),
          CODE,
          "Họp",
          MeetingStatus.ACTIVE,
          null,
          null,
          "meeting-x",
          false,
          false,
          false);

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(recordingRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    when(recordingStorage.publicUrl(anyString()))
        .thenAnswer(call -> PUBLIC_BASE + call.<String>getArgument(0));
  }

  private Recording active() {
    return Recording.start(
        UUID.randomUUID(), meeting.id(), sessionId, hostId, "EG_1", CODE + "/a.mp4", STARTED);
  }

  @Test
  void startBeginsRoomCompositeEgressAndStoresRecording() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(egressGateway.startRoomComposite(any(), any())).thenReturn("EG_1");

    RecordingService.RecordingView view = service.start(CODE, hostId);

    assertThat(view.status()).isEqualTo(RecordingStatus.RECORDING);
    assertThat(view.startedByParticipantId()).isEqualTo(hostId);
    assertThat(view.fileLocation()).isEqualTo(CODE + "/" + view.id() + ".mp4");
    assertThat(view.fileUrl()).isEqualTo(PUBLIC_BASE + view.fileLocation());
    assertThat(view.startedAt()).isEqualTo(NOW);
    assertThat(view.endedAt()).isNull();
    verify(participantDirectory).requireHost(meeting.id(), hostId);
    ArgumentCaptor<Recording> saved = ArgumentCaptor.forClass(Recording.class);
    verify(recordingRepository).save(saved.capture());
    assertThat(saved.getValue().egressId()).isEqualTo("EG_1");
    assertThat(saved.getValue().sessionId()).isEqualTo(sessionId);
    assertThat(saved.getValue().meetingId()).isEqualTo(meeting.id());
  }

  @Test
  void startPassesRelativeLocationToEgressAsObjectKey() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(egressGateway.startRoomComposite(any(), any())).thenReturn("EG_1");

    RecordingService.RecordingView view = service.start(CODE, hostId);

    verify(egressGateway).startRoomComposite("meeting-x", view.fileLocation());
  }

  @Test
  void startFailsWith409WhenMeetingIsNotLive() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.empty());

    assertStatus(() -> service.start(CODE, hostId), HttpStatus.CONFLICT);

    verifyNoInteractions(egressGateway);
    verify(recordingRepository, never()).save(any());
  }

  @Test
  void startFailsWith409WhenAlreadyRecording() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(recordingRepository.findActive(meeting.id())).thenReturn(List.of(active()));

    assertStatus(() -> service.start(CODE, hostId), HttpStatus.CONFLICT);

    verifyNoInteractions(egressGateway);
    verify(recordingRepository, never()).save(any());
  }

  @Test
  void startDoesNotStoreRecordingWhenStorageIsNotConfigured() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(egressGateway.startRoomComposite(any(), any()))
        .thenThrow(new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE));

    assertStatus(() -> service.start(CODE, hostId), HttpStatus.SERVICE_UNAVAILABLE);

    verify(recordingRepository, never()).save(any());
  }

  @Test
  void startRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), hostId);

    assertStatus(() -> service.start(CODE, hostId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(egressGateway);
  }

  @Test
  void startFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.start("gm-none", hostId), HttpStatus.NOT_FOUND);
  }

  @Test
  void stopStopsEgressAndMarksRecordingCompleted() {
    when(recordingRepository.findActive(meeting.id())).thenReturn(List.of(active()));

    RecordingService.RecordingView view = service.stop(CODE, hostId);

    assertThat(view.status()).isEqualTo(RecordingStatus.COMPLETED);
    assertThat(view.endedAt()).isEqualTo(NOW);
    verify(egressGateway).stop("EG_1");
    verify(participantDirectory).requireHost(meeting.id(), hostId);
  }

  @Test
  void stopFailsWith409WhenNothingIsRecording() {
    when(recordingRepository.findActive(meeting.id())).thenReturn(List.of());

    assertStatus(() -> service.stop(CODE, hostId), HttpStatus.CONFLICT);

    verifyNoInteractions(egressGateway);
  }

  @Test
  void stopRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), hostId);

    assertStatus(() -> service.stop(CODE, hostId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(egressGateway);
  }

  @Test
  void listReturnsRecordingViewsForMember() {
    Recording first = active();
    Recording second = active().end(RecordingStatus.COMPLETED, NOW);
    when(recordingRepository.findByMeeting(meeting.id())).thenReturn(List.of(first, second));

    List<RecordingService.RecordingView> views = service.list(CODE, hostId);

    verify(participantDirectory).requireMember(meeting.id(), hostId);
    assertThat(views)
        .extracting(RecordingService.RecordingView::status)
        .containsExactly(RecordingStatus.RECORDING, RecordingStatus.COMPLETED);
    assertThat(views.get(0).fileUrl()).isEqualTo(PUBLIC_BASE + first.fileLocation());
    assertThat(views.get(1).endedAt()).isEqualTo(NOW);
  }

  @Test
  void listHasNoUrlWhenPublicUrlIsNotConfigured() {
    when(recordingStorage.publicUrl(anyString())).thenReturn(null);
    Recording recording = active();
    when(recordingRepository.findByMeeting(meeting.id())).thenReturn(List.of(recording));

    RecordingService.RecordingView view = service.list(CODE, hostId).get(0);

    assertThat(view.fileUrl()).isNull();
    assertThat(view.fileLocation()).isEqualTo(recording.fileLocation());
  }

  @Test
  void listRequiresMember() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), hostId);

    assertStatus(() -> service.list(CODE, hostId), HttpStatus.FORBIDDEN);

    verify(recordingRepository, never()).findByMeeting(any());
  }

  @Test
  void onSessionEndedCompletesEveryActiveRecordingWithoutCallingEgress() {
    Recording first = active();
    Recording second = active();
    when(recordingRepository.findActive(meeting.id())).thenReturn(List.of(first, second));

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    ArgumentCaptor<Recording> saved = ArgumentCaptor.forClass(Recording.class);
    verify(recordingRepository, times(2)).save(saved.capture());
    assertThat(saved.getAllValues())
        .extracting(Recording::status)
        .containsOnly(RecordingStatus.COMPLETED);
    assertThat(saved.getAllValues()).extracting(Recording::endedAt).containsOnly(NOW);
    verifyNoInteractions(egressGateway);
  }

  @Test
  void onSessionEndedDoesNothingWhenNothingIsRecording() {
    when(recordingRepository.findActive(meeting.id())).thenReturn(List.of());

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verify(recordingRepository, never()).save(any());
  }

  @Test
  void onEgressEndedMarksRecordingCompleted() {
    Recording recording = active();
    when(recordingRepository.findByEgressId("EG_1")).thenReturn(Optional.of(recording));

    service.onEgressEnded("EG_1", true);

    ArgumentCaptor<Recording> saved = ArgumentCaptor.forClass(Recording.class);
    verify(recordingRepository).save(saved.capture());
    assertThat(saved.getValue().status()).isEqualTo(RecordingStatus.COMPLETED);
    assertThat(saved.getValue().endedAt()).isEqualTo(NOW);
  }

  @Test
  void onEgressEndedMarksRecordingFailedWhenNotCompleted() {
    when(recordingRepository.findByEgressId("EG_1")).thenReturn(Optional.of(active()));

    service.onEgressEnded("EG_1", false);

    ArgumentCaptor<Recording> saved = ArgumentCaptor.forClass(Recording.class);
    verify(recordingRepository).save(saved.capture());
    assertThat(saved.getValue().status()).isEqualTo(RecordingStatus.FAILED);
  }

  @Test
  void onEgressEndedKeepsEarlierEndTime() {
    Instant earlier = STARTED.plusSeconds(60);
    Recording ended = active().end(RecordingStatus.COMPLETED, earlier);
    when(recordingRepository.findByEgressId("EG_1")).thenReturn(Optional.of(ended));

    service.onEgressEnded("EG_1", true);

    ArgumentCaptor<Recording> saved = ArgumentCaptor.forClass(Recording.class);
    verify(recordingRepository).save(saved.capture());
    assertThat(saved.getValue().endedAt()).isEqualTo(earlier);
  }

  @Test
  void onEgressEndedIgnoresUnknownEgress() {
    service.onEgressEnded("EG_unknown", true);

    verify(recordingRepository, never()).save(any());
  }
}
