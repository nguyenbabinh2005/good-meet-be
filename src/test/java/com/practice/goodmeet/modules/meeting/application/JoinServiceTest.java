package com.practice.goodmeet.modules.meeting.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.contract.MediaToken;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.meeting.domain.JoinRequest;
import com.practice.goodmeet.modules.meeting.domain.JoinRequestStore;
import com.practice.goodmeet.modules.meeting.domain.Meeting;
import com.practice.goodmeet.modules.meeting.domain.MeetingRepository;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantInfo;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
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

class JoinServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final MeetingRepository meetingRepository = mock(MeetingRepository.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final MediaRoom mediaRoom = mock(MediaRoom.class);
  private final JoinRequestStore requestStore = mock(JoinRequestStore.class);
  private final MeetingNotifier notifier = mock(MeetingNotifier.class);

  private final JoinService service =
      new JoinService(
          meetingRepository,
          participantDirectory,
          mediaRoom,
          requestStore,
          notifier,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final MediaToken token = new MediaToken("ws://livekit", "jwt", NOW.plusSeconds(600));
  private final UUID hostUserId = UUID.randomUUID();
  private final UUID hostParticipantId = UUID.randomUUID();
  private final Meeting meeting = Meeting.instant(CODE, "Họp", NOW);
  private final ParticipantInfo host =
      new ParticipantInfo(
          hostParticipantId, meeting.id(), hostUserId, "Host", ParticipantRole.HOST, "user_host");

  @BeforeEach
  void setUp() {
    when(meetingRepository.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(meetingRepository.findById(meeting.id())).thenReturn(Optional.of(meeting));
    when(meetingRepository.save(any(Meeting.class))).thenAnswer(call -> call.getArgument(0));
    when(requestStore.save(any(JoinRequest.class))).thenAnswer(call -> call.getArgument(0));
    when(mediaRoom.issueToken(any(), any(), any(), org.mockito.ArgumentMatchers.anyBoolean()))
        .thenReturn(token);
  }

  private void hostIsKnown() {
    when(participantDirectory.findByUser(meeting.id(), hostUserId)).thenReturn(Optional.of(host));
  }

  private void useMeeting(Meeting other) {
    when(meetingRepository.findByPublicCode(CODE)).thenReturn(Optional.of(other));
    when(meetingRepository.findById(other.id())).thenReturn(Optional.of(other));
  }

  @Test
  void joinAdmitsHostOfActiveMeetingWithModeratorToken() {
    hostIsKnown();

    JoinService.JoinOutcome outcome = service.join(CODE, hostUserId, "Host");

    assertThat(outcome.requestId()).isNull();
    JoinService.JoinResult result = outcome.joined();
    assertThat(result.meetingId()).isEqualTo(meeting.id());
    assertThat(result.publicCode()).isEqualTo(CODE);
    assertThat(result.participantId()).isEqualTo(hostParticipantId);
    assertThat(result.displayName()).isEqualTo("Host");
    assertThat(result.role()).isEqualTo(ParticipantRole.HOST);
    assertThat(result.mediaUrl()).isEqualTo("ws://livekit");
    assertThat(result.mediaToken()).isEqualTo("jwt");
    assertThat(result.mediaTokenExpiresAt()).isEqualTo(token.expiresAt());
    verify(mediaRoom).issueToken(meeting.mediaRoomId(), "user_host", "Host", true);
    verify(meetingRepository, never()).save(any(Meeting.class));
    verifyNoInteractions(requestStore, notifier);
  }

  @Test
  void joinStartsScheduledMeetingWhenHostJoins() {
    Meeting scheduled =
        Meeting.scheduled(CODE, "Họp", NOW.plusSeconds(3600), NOW.plusSeconds(7200), NOW);
    useMeeting(scheduled);
    when(participantDirectory.findByUser(scheduled.id(), hostUserId))
        .thenReturn(
            Optional.of(
                new ParticipantInfo(
                    hostParticipantId,
                    scheduled.id(),
                    hostUserId,
                    "Host",
                    ParticipantRole.HOST,
                    "user_host")));

    JoinService.JoinOutcome outcome = service.join(CODE, hostUserId, "Host");

    ArgumentCaptor<Meeting> captor = ArgumentCaptor.forClass(Meeting.class);
    verify(meetingRepository).save(captor.capture());
    assertThat(captor.getValue().status()).isEqualTo(MeetingStatus.ACTIVE);
    assertThat(outcome.joined()).isNotNull();
  }

  @Test
  void joinPutsGuestInWaitingRoomAndNotifiesHost() {
    JoinService.JoinOutcome outcome = service.join(CODE, null, "  Khách ");

    assertThat(outcome.joined()).isNull();
    assertThat(outcome.requestId()).isNotNull();
    ArgumentCaptor<JoinRequest> saved = ArgumentCaptor.forClass(JoinRequest.class);
    verify(requestStore).save(saved.capture());
    assertThat(saved.getValue().id()).isEqualTo(outcome.requestId());
    assertThat(saved.getValue().meetingId()).isEqualTo(meeting.id());
    assertThat(saved.getValue().userId()).isNull();
    assertThat(saved.getValue().displayName()).isEqualTo("Khách");
    assertThat(saved.getValue().requestedAt()).isEqualTo(NOW);
    ArgumentCaptor<MeetingNotifier.WaitingRoomEvent> event =
        ArgumentCaptor.forClass(MeetingNotifier.WaitingRoomEvent.class);
    verify(notifier).waitingRoomChanged(eq(meeting.id()), event.capture());
    assertThat(event.getValue().type()).isEqualTo("REQUESTED");
    assertThat(event.getValue().requestId()).isEqualTo(outcome.requestId());
    assertThat(event.getValue().displayName()).isEqualTo("Khách");
    assertThat(event.getValue().requestedAt()).isEqualTo(NOW);
    verify(participantDirectory, never()).join(any(), any(), any(), any());
  }

  @Test
  void joinPutsRegisteredUserWhoIsNotHostInWaitingRoom() {
    UUID userId = UUID.randomUUID();
    when(participantDirectory.findByUser(meeting.id(), userId))
        .thenReturn(
            Optional.of(
                new ParticipantInfo(
                    UUID.randomUUID(),
                    meeting.id(),
                    userId,
                    "An",
                    ParticipantRole.PARTICIPANT,
                    "user_an")));

    JoinService.JoinOutcome outcome = service.join(CODE, userId, "An");

    assertThat(outcome.joined()).isNull();
    assertThat(outcome.requestId()).isNotNull();
  }

  @Test
  void joinPutsUserWithoutParticipantRecordInWaitingRoom() {
    UUID userId = UUID.randomUUID();

    JoinService.JoinOutcome outcome = service.join(CODE, userId, "An");

    assertThat(outcome.requestId()).isNotNull();
    ArgumentCaptor<JoinRequest> saved = ArgumentCaptor.forClass(JoinRequest.class);
    verify(requestStore).save(saved.capture());
    assertThat(saved.getValue().userId()).isEqualTo(userId);
  }

  @Test
  void joinNormalizesCode() {
    hostIsKnown();

    JoinService.JoinOutcome outcome = service.join("  GM-ABCD-EFGH ", hostUserId, "Host");

    assertThat(outcome.joined().publicCode()).isEqualTo(CODE);
  }

  @Test
  void joinRejectsNonHostWhenMeetingHasNotStarted() {
    useMeeting(Meeting.scheduled(CODE, "Họp", NOW.plusSeconds(3600), NOW.plusSeconds(7200), NOW));

    assertStatus(() -> service.join(CODE, null, "Khách"), HttpStatus.FORBIDDEN);

    verifyNoInteractions(requestStore, notifier);
  }

  @Test
  void joinRejectsBlankDisplayName() {
    assertStatus(() -> service.join(CODE, null, "   "), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(requestStore, notifier);
  }

  @Test
  void joinRejectsNullDisplayName() {
    assertStatus(() -> service.join(CODE, null, null), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(requestStore, notifier);
  }

  @Test
  void joinFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.join("gm-none", null, "Khách"), HttpStatus.NOT_FOUND);
  }

  @Test
  void joinFailsWith410WhenMeetingEnded() {
    useMeeting(meeting.ended());

    assertStatus(() -> service.join(CODE, null, "Khách"), HttpStatus.GONE);
  }

  @Test
  void joinFailsWith410WhenMeetingCancelled() {
    useMeeting(
        Meeting.scheduled(CODE, "Họp", NOW.plusSeconds(3600), NOW.plusSeconds(7200), NOW)
            .cancelled());

    assertStatus(() -> service.join(CODE, null, "Khách"), HttpStatus.GONE);
  }

  @Test
  void joinFailsWith410EvenForHostWhenMeetingEnded() {
    useMeeting(meeting.ended());
    hostIsKnown();

    assertStatus(() -> service.join(CODE, hostUserId, "Host"), HttpStatus.GONE);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void waitingReturnsPendingRequestsForHost() {
    JoinRequest first = JoinRequest.of(meeting.id(), null, "A", NOW);
    JoinRequest second = JoinRequest.of(meeting.id(), UUID.randomUUID(), "B", NOW.plusSeconds(5));
    when(requestStore.findByMeeting(meeting.id())).thenReturn(List.of(first, second));

    List<JoinService.WaitingRequest> waiting = service.waiting(CODE, hostParticipantId);

    assertThat(waiting)
        .extracting(
            JoinService.WaitingRequest::requestId,
            JoinService.WaitingRequest::displayName,
            JoinService.WaitingRequest::requestedAt)
        .containsExactly(
            org.assertj.core.api.Assertions.tuple(first.id(), "A", NOW),
            org.assertj.core.api.Assertions.tuple(second.id(), "B", NOW.plusSeconds(5)));
    verify(participantDirectory).requireHost(meeting.id(), hostParticipantId);
  }

  @Test
  void waitingFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.waiting("gm-none", hostParticipantId), HttpStatus.NOT_FOUND);
  }

  @Test
  void waitingRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), hostParticipantId);

    assertStatus(() -> service.waiting(CODE, hostParticipantId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(requestStore);
  }

  @Test
  void decideApprovesRegisteredUserAsParticipant() {
    UUID userId = UUID.randomUUID();
    JoinRequest request = JoinRequest.of(meeting.id(), userId, "An", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));
    ParticipantInfo participant =
        new ParticipantInfo(
            UUID.randomUUID(), meeting.id(), userId, "An", ParticipantRole.PARTICIPANT, "user_an");
    when(participantDirectory.join(meeting.id(), userId, "An", ParticipantRole.PARTICIPANT))
        .thenReturn(participant);

    service.decide(request.id(), hostParticipantId, true);

    verify(participantDirectory).requireHost(meeting.id(), hostParticipantId);
    verify(mediaRoom).issueToken(meeting.mediaRoomId(), "user_an", "An", false);
    ArgumentCaptor<MeetingNotifier.JoinDecision> decision =
        ArgumentCaptor.forClass(MeetingNotifier.JoinDecision.class);
    verify(notifier).joinRequestDecided(eq(request.id()), decision.capture());
    assertThat(decision.getValue().approved()).isTrue();
    assertThat(decision.getValue().result().participantId()).isEqualTo(participant.id());
    assertThat(decision.getValue().result().role()).isEqualTo(ParticipantRole.PARTICIPANT);
    assertThat(decision.getValue().result().mediaToken()).isEqualTo("jwt");
    verify(requestStore).deleteById(request.id());
  }

  @Test
  void decideApprovesAnonymousRequestAsGuest() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));
    when(participantDirectory.join(meeting.id(), null, "Khách", ParticipantRole.GUEST))
        .thenReturn(
            new ParticipantInfo(
                UUID.randomUUID(),
                meeting.id(),
                null,
                "Khách",
                ParticipantRole.GUEST,
                "guest_x"));

    service.decide(request.id(), hostParticipantId, true);

    verify(participantDirectory).join(meeting.id(), null, "Khách", ParticipantRole.GUEST);
    ArgumentCaptor<MeetingNotifier.JoinDecision> decision =
        ArgumentCaptor.forClass(MeetingNotifier.JoinDecision.class);
    verify(notifier).joinRequestDecided(eq(request.id()), decision.capture());
    assertThat(decision.getValue().result().role()).isEqualTo(ParticipantRole.GUEST);
  }

  @Test
  void decideNotifiesWaitingRoomThatRequestIsResolved() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));

    service.decide(request.id(), hostParticipantId, false);

    ArgumentCaptor<MeetingNotifier.WaitingRoomEvent> event =
        ArgumentCaptor.forClass(MeetingNotifier.WaitingRoomEvent.class);
    verify(notifier).waitingRoomChanged(eq(meeting.id()), event.capture());
    assertThat(event.getValue().type()).isEqualTo("RESOLVED");
    assertThat(event.getValue().requestId()).isEqualTo(request.id());
    assertThat(event.getValue().displayName()).isEqualTo("Khách");
    assertThat(event.getValue().requestedAt()).isEqualTo(NOW);
  }

  @Test
  void decideRejectionCreatesNoParticipantAndSendsEmptyResult() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));

    service.decide(request.id(), hostParticipantId, false);

    verify(participantDirectory, never()).join(any(), any(), any(), any());
    ArgumentCaptor<MeetingNotifier.JoinDecision> decision =
        ArgumentCaptor.forClass(MeetingNotifier.JoinDecision.class);
    verify(notifier).joinRequestDecided(eq(request.id()), decision.capture());
    assertThat(decision.getValue().approved()).isFalse();
    assertThat(decision.getValue().result()).isNull();
    verify(requestStore).deleteById(request.id());
  }

  @Test
  void decideFailsWith404WhenRequestIsUnknown() {
    UUID requestId = UUID.randomUUID();

    assertStatus(() -> service.decide(requestId, hostParticipantId, true), HttpStatus.NOT_FOUND);

    verify(requestStore, never()).deleteById(any());
    verifyNoInteractions(notifier);
  }

  @Test
  void decideFailsWith404WhenMeetingOfRequestIsUnknown() {
    JoinRequest request = JoinRequest.of(UUID.randomUUID(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));

    assertStatus(() -> service.decide(request.id(), hostParticipantId, true), HttpStatus.NOT_FOUND);

    verify(requestStore, never()).deleteById(any());
  }

  @Test
  void decideRequiresHost() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), hostParticipantId);

    assertStatus(() -> service.decide(request.id(), hostParticipantId, true), HttpStatus.FORBIDDEN);

    verifyNoInteractions(notifier);
    verify(requestStore, never()).deleteById(any());
  }

  @Test
  void decideApprovalFailsWith410WhenMeetingEnded() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));
    useMeeting(meeting.ended());

    assertStatus(() -> service.decide(request.id(), hostParticipantId, true), HttpStatus.GONE);

    verify(participantDirectory, never()).join(any(), any(), any(), any());
    verifyNoInteractions(notifier);
    verify(requestStore, never()).deleteById(any());
  }

  @Test
  void decideRejectionStillWorksWhenMeetingEnded() {
    JoinRequest request = JoinRequest.of(meeting.id(), null, "Khách", NOW);
    when(requestStore.findById(request.id())).thenReturn(Optional.of(request));
    useMeeting(meeting.ended());

    service.decide(request.id(), hostParticipantId, false);

    verify(requestStore).deleteById(request.id());
  }
}
