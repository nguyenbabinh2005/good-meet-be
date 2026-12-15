package com.practice.goodmeet.modules.transcript.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import com.practice.goodmeet.modules.meeting.contract.MeetingSettings;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import com.practice.goodmeet.modules.transcript.domain.PendingUtterance;
import com.practice.goodmeet.modules.transcript.domain.PendingUtteranceStore;
import com.practice.goodmeet.modules.transcript.domain.Transcript;
import com.practice.goodmeet.modules.transcript.domain.TranscriptRepository;
import java.time.Clock;
import java.time.Duration;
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

class TranscriptServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:10Z");
  private static final Instant SPOKEN = Instant.parse("2026-01-01T00:00:03Z");
  private static final String CODE = "gm-abcd-efgh";

  private final TranscriptRepository transcriptRepository = mock(TranscriptRepository.class);
  private final PendingUtteranceStore pendingStore = mock(PendingUtteranceStore.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final MeetingSettings meetingSettings = mock(MeetingSettings.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);

  private final TranscriptService service =
      new TranscriptService(
          transcriptRepository,
          pendingStore,
          meetingLookup,
          meetingSettings,
          participantDirectory,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID meetingId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();
  private final MeetingInfo meeting = meetingWithNotes(true);
  private final ParticipantInfo speaker =
      new ParticipantInfo(
          UUID.randomUUID(),
          meeting.id(),
          UUID.randomUUID(),
          "An",
          ParticipantRole.PARTICIPANT,
          "user_an");

  private MeetingInfo meetingWithNotes(boolean notes) {
    return new MeetingInfo(
        meetingId,
        CODE,
        "Họp",
        MeetingStatus.ACTIVE,
        null,
        null,
        "meeting-x",
        false,
        notes,
        false);
  }

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.of(meeting));
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(participantDirectory.findById(speaker.id())).thenReturn(Optional.of(speaker));
  }

  private String identity() {
    return "user_" + speaker.id();
  }

  private PendingUtterance utterance(String text, String language) {
    return PendingUtterance.start(
        meeting.id(), sessionId, speaker.id(), "An", language, text, SPOKEN);
  }

  private Transcript savedTranscript() {
    ArgumentCaptor<Transcript> captor = ArgumentCaptor.forClass(Transcript.class);
    verify(transcriptRepository).save(captor.capture());
    return captor.getValue();
  }

  private PendingUtterance appended() {
    ArgumentCaptor<PendingUtterance> captor = ArgumentCaptor.forClass(PendingUtterance.class);
    verify(pendingStore).append(captor.capture());
    return captor.getValue();
  }

  @Test
  void setNotesUpdatesOnlyNotesFlagForHost() {
    UUID hostId = UUID.randomUUID();

    TranscriptService.NotesView view = service.setNotes(CODE, hostId, true);

    assertThat(view.enabled()).isTrue();
    verify(participantDirectory).requireHost(meeting.id(), hostId);
    verify(meetingSettings).update(meeting.id(), null, true, null);
  }

  @Test
  void setNotesCanDisable() {
    TranscriptService.NotesView view = service.setNotes(CODE, UUID.randomUUID(), false);

    assertThat(view.enabled()).isFalse();
    verify(meetingSettings).update(meeting.id(), null, false, null);
  }

  @Test
  void setNotesRequiresHost() {
    UUID participantId = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), participantId);

    assertStatus(() -> service.setNotes(CODE, participantId, true), HttpStatus.FORBIDDEN);

    verifyNoInteractions(meetingSettings);
  }

  @Test
  void setNotesFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.setNotes("gm-none", UUID.randomUUID(), true), HttpStatus.NOT_FOUND);
  }

  @Test
  void receiveStoresNormalizedPendingUtterance() {
    service.receive(CODE, identity(), "  xin   chào\n bạn ", " vi ");

    PendingUtterance pending = appended();
    assertThat(pending.meetingId()).isEqualTo(meeting.id());
    assertThat(pending.sessionId()).isEqualTo(sessionId);
    assertThat(pending.participantId()).isEqualTo(speaker.id());
    assertThat(pending.speakerName()).isEqualTo("An");
    assertThat(pending.content()).isEqualTo("xin chào bạn");
    assertThat(pending.language()).isEqualTo("vi");
    assertThat(pending.firstSpokenAt()).isEqualTo(NOW);
    assertThat(pending.lastReceivedAt()).isEqualTo(NOW);
  }

  @Test
  void receiveTurnsBlankLanguageIntoNull() {
    service.receive(CODE, identity(), "hi", "   ");

    assertThat(appended().language()).isNull();
  }

  @Test
  void receiveKeepsNullLanguage() {
    service.receive(CODE, identity(), "hi", null);

    assertThat(appended().language()).isNull();
  }

  @Test
  void receiveAcceptsGuestIdentity() {
    service.receive(CODE, "guest_" + speaker.id(), "hi", "vi");

    assertThat(appended().participantId()).isEqualTo(speaker.id());
  }

  @Test
  void receiveIgnoresNullContent() {
    service.receive(CODE, identity(), null, "vi");

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveIgnoresBlankContent() {
    service.receive(CODE, identity(), "  \n ", "vi");

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveIgnoresContentWhenNotesAreDisabled() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meetingWithNotes(false)));

    service.receive(CODE, identity(), "hi", "vi");

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveIgnoresContentWhenThereIsNoActiveSession() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.empty());

    service.receive(CODE, identity(), "hi", "vi");

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveRejectsIdentityWithoutUuid() {
    assertStatus(() -> service.receive(CODE, "agent", "hi", "vi"), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveRejectsIdentityWithMalformedUuid() {
    assertStatus(() -> service.receive(CODE, "user_not-a-uuid", "hi", "vi"), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveFailsWith404WhenSpeakerIsUnknown() {
    assertStatus(
        () -> service.receive(CODE, "user_" + UUID.randomUUID(), "hi", "vi"), HttpStatus.NOT_FOUND);

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveFailsWith404WhenSpeakerBelongsToAnotherMeeting() {
    UUID stranger = UUID.randomUUID();
    when(participantDirectory.findById(stranger))
        .thenReturn(
            Optional.of(
                new ParticipantInfo(
                    stranger,
                    UUID.randomUUID(),
                    null,
                    "Khác",
                    ParticipantRole.GUEST,
                    "guest_" + stranger)));

    assertStatus(() -> service.receive(CODE, "guest_" + stranger, "hi", "vi"), HttpStatus.NOT_FOUND);

    verifyNoInteractions(pendingStore);
  }

  @Test
  void receiveFailsWith404WhenMeetingIsUnknown() {
    assertStatus(
        () -> service.receive("gm-none", identity(), "hi", "vi"), HttpStatus.NOT_FOUND);
  }

  @Test
  void historyReturnsTranscriptViewsForMember() {
    UUID memberId = UUID.randomUUID();
    Transcript first =
        Transcript.create(meeting.id(), sessionId, speaker.id(), "An", "Xin chào", "vi", SPOKEN);
    Transcript second =
        Transcript.create(meeting.id(), sessionId, speaker.id(), "An", "Hello", null, NOW);
    when(transcriptRepository.findByMeeting(meeting.id())).thenReturn(List.of(first, second));

    List<TranscriptService.TranscriptView> history = service.history(CODE, memberId);

    verify(participantDirectory).requireMember(meeting.id(), memberId);
    assertThat(history)
        .extracting(
            TranscriptService.TranscriptView::id,
            TranscriptService.TranscriptView::speakerName,
            TranscriptService.TranscriptView::content,
            TranscriptService.TranscriptView::language,
            TranscriptService.TranscriptView::spokenAt)
        .containsExactly(
            org.assertj.core.api.Assertions.tuple(first.id(), "An", "Xin chào", "vi", SPOKEN),
            org.assertj.core.api.Assertions.tuple(second.id(), "An", "Hello", null, NOW));
    assertThat(history.get(0).sessionId()).isEqualTo(sessionId);
    assertThat(history.get(0).participantId()).isEqualTo(speaker.id());
  }

  @Test
  void historyRequiresMember() {
    UUID memberId = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), memberId);

    assertStatus(() -> service.history(CODE, memberId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(transcriptRepository);
  }

  @Test
  void flushIdleRemovesUtterancesIdleForMoreThanDebounce() {
    service.flushIdle();

    verify(pendingStore).removeIdle(NOW.minus(Duration.ofSeconds(2)));
  }

  @Test
  void flushIdleSavesIdleUtteranceAsTranscript() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of(utterance("Xin chào", "vi")));

    service.flushIdle();

    Transcript saved = savedTranscript();
    assertThat(saved.meetingId()).isEqualTo(meeting.id());
    assertThat(saved.sessionId()).isEqualTo(sessionId);
    assertThat(saved.participantId()).isEqualTo(speaker.id());
    assertThat(saved.speakerName()).isEqualTo("An");
    assertThat(saved.content()).isEqualTo("Xin chào");
    assertThat(saved.language()).isEqualTo("vi");
    assertThat(saved.spokenAt()).isEqualTo(SPOKEN);
  }

  @Test
  void flushIdleSavesEveryIdleUtterance() {
    when(pendingStore.removeIdle(any()))
        .thenReturn(List.of(utterance("một", "vi"), utterance("hai", "vi")));

    service.flushIdle();

    verify(transcriptRepository, times(2)).save(any(Transcript.class));
  }

  @Test
  void flushIdleSkipsDuplicateOfLatestTranscriptIgnoringCase() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of(utterance("xin chào", "vi")));
    when(transcriptRepository.findLatest(sessionId, speaker.id()))
        .thenReturn(
            Optional.of(
                Transcript.create(
                    meeting.id(), sessionId, speaker.id(), "An", "XIN CHÀO", "vi", SPOKEN)));

    service.flushIdle();

    verify(transcriptRepository, never()).save(any(Transcript.class));
  }

  @Test
  void flushIdleKeepsUtteranceDifferentFromLatestTranscript() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of(utterance("tạm biệt", "vi")));
    when(transcriptRepository.findLatest(sessionId, speaker.id()))
        .thenReturn(
            Optional.of(
                Transcript.create(
                    meeting.id(), sessionId, speaker.id(), "An", "xin chào", "vi", SPOKEN)));

    service.flushIdle();

    assertThat(savedTranscript().content()).isEqualTo("tạm biệt");
  }

  @Test
  void flushIdleSkipsWhenNotesWereDisabledMeanwhile() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of(utterance("Xin chào", "vi")));
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.of(meetingWithNotes(false)));

    service.flushIdle();

    verify(transcriptRepository, never()).save(any(Transcript.class));
  }

  @Test
  void flushIdleSkipsWhenMeetingIsMissing() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of(utterance("Xin chào", "vi")));
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.empty());

    service.flushIdle();

    verify(transcriptRepository, never()).save(any(Transcript.class));
  }

  @Test
  void flushIdleDoesNothingWhenNothingIsIdle() {
    when(pendingStore.removeIdle(any())).thenReturn(List.of());

    service.flushIdle();

    verifyNoInteractions(transcriptRepository);
  }

  @Test
  void onSessionEndedFlushesAllPendingUtterancesOfMeeting() {
    when(pendingStore.removeByMeeting(meeting.id())).thenReturn(List.of(utterance("Kết thúc", "vi")));

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    assertThat(savedTranscript().content()).isEqualTo("Kết thúc");
  }

  @Test
  void onSessionEndedDoesNothingWhenNothingIsPending() {
    when(pendingStore.removeByMeeting(meeting.id())).thenReturn(List.of());

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verifyNoInteractions(transcriptRepository);
  }
}
