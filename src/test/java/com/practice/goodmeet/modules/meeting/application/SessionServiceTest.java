package com.practice.goodmeet.modules.meeting.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.domain.Meeting;
import com.practice.goodmeet.modules.meeting.domain.MeetingRepository;
import com.practice.goodmeet.modules.meeting.domain.MeetingSession;
import com.practice.goodmeet.modules.meeting.domain.ParticipantSession;
import com.practice.goodmeet.modules.meeting.domain.SessionRepository;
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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;

class SessionServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant EARLIER = Instant.parse("2025-12-31T23:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final MeetingRepository meetingRepository = mock(MeetingRepository.class);
  private final SessionRepository sessionRepository = mock(SessionRepository.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final MediaRoom mediaRoom = mock(MediaRoom.class);
  private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

  private final SessionService service =
      new SessionService(
          meetingRepository,
          sessionRepository,
          participantDirectory,
          mediaRoom,
          eventPublisher,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final Meeting meeting = Meeting.instant(CODE, "Họp", NOW);
  private final MeetingSession session = MeetingSession.open(meeting.id(), EARLIER);
  private final UUID participantId = UUID.randomUUID();
  private final ParticipantInfo participant =
      new ParticipantInfo(
          participantId,
          meeting.id(),
          UUID.randomUUID(),
          "An",
          ParticipantRole.PARTICIPANT,
          "user_" + participantId);

  @BeforeEach
  void setUp() {
    when(meetingRepository.findByMediaRoomId(meeting.mediaRoomId())).thenReturn(Optional.of(meeting));
    when(sessionRepository.save(any(MeetingSession.class))).thenAnswer(call -> call.getArgument(0));
    when(sessionRepository.save(any(ParticipantSession.class)))
        .thenAnswer(call -> call.getArgument(0));
    when(participantDirectory.findById(participantId)).thenReturn(Optional.of(participant));
  }

  private MediaRoom.WebhookEvent event(String name, String roomId, String identity) {
    return new MediaRoom.WebhookEvent(name, roomId, identity);
  }

  private ParticipantSession savedParticipantSession() {
    ArgumentCaptor<ParticipantSession> captor = ArgumentCaptor.forClass(ParticipantSession.class);
    verify(sessionRepository).save(captor.capture());
    return captor.getValue();
  }

  private MeetingSession savedMeetingSession() {
    ArgumentCaptor<MeetingSession> captor = ArgumentCaptor.forClass(MeetingSession.class);
    verify(sessionRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  void handleWebhookIgnoresEventWithoutName() {
    service.handleWebhook(event(null, meeting.mediaRoomId(), null));

    verifyNoInteractions(meetingRepository, sessionRepository, eventPublisher);
  }

  @Test
  void handleWebhookIgnoresEventWithoutRoom() {
    service.handleWebhook(event("room_started", null, null));

    verifyNoInteractions(meetingRepository, sessionRepository, eventPublisher);
  }

  @Test
  void handleWebhookIgnoresUnknownRoom() {
    service.handleWebhook(event("room_started", "other-room", null));

    verifyNoInteractions(sessionRepository, eventPublisher);
  }

  @Test
  void handleWebhookIgnoresUnknownEventType() {
    service.handleWebhook(event("track_published", meeting.mediaRoomId(), null));

    verifyNoInteractions(sessionRepository, eventPublisher);
  }

  @Test
  void roomStartedOpensSessionWhenNoneIsActive() {
    service.handleWebhook(event("room_started", meeting.mediaRoomId(), null));

    MeetingSession saved = savedMeetingSession();
    assertThat(saved.meetingId()).isEqualTo(meeting.id());
    assertThat(saved.status()).isEqualTo(MeetingSession.Status.ACTIVE);
    assertThat(saved.startedAt()).isEqualTo(NOW);
    assertThat(saved.endedAt()).isNull();
  }

  @Test
  void roomStartedReusesActiveSession() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    service.handleWebhook(event("room_started", meeting.mediaRoomId(), null));

    verify(sessionRepository, never()).save(any(MeetingSession.class));
  }

  @Test
  void roomFinishedClosesOpenParticipantSessionsEndsSessionAndPublishesEvent() {
    ParticipantSession open = ParticipantSession.open(participantId, session.id(), EARLIER);
    when(sessionRepository.findActiveForUpdate(meeting.id())).thenReturn(Optional.of(session));
    when(sessionRepository.findOpenParticipantSessions(session.id())).thenReturn(List.of(open));

    service.handleWebhook(event("room_finished", meeting.mediaRoomId(), null));

    ArgumentCaptor<ParticipantSession> closed = ArgumentCaptor.forClass(ParticipantSession.class);
    verify(sessionRepository).save(closed.capture());
    assertThat(closed.getValue().id()).isEqualTo(open.id());
    assertThat(closed.getValue().leftAt()).isEqualTo(NOW);
    ArgumentCaptor<MeetingSession> ended = ArgumentCaptor.forClass(MeetingSession.class);
    verify(sessionRepository).save(ended.capture());
    assertThat(ended.getValue().id()).isEqualTo(session.id());
    assertThat(ended.getValue().status()).isEqualTo(MeetingSession.Status.ENDED);
    assertThat(ended.getValue().endedAt()).isEqualTo(NOW);
    verify(eventPublisher).publishEvent(new MeetingSessionEndedEvent(meeting.id(), session.id()));
  }

  @Test
  void roomFinishedDoesNothingWhenNoSessionIsActive() {
    when(sessionRepository.findActiveForUpdate(meeting.id())).thenReturn(Optional.empty());

    service.handleWebhook(event("room_finished", meeting.mediaRoomId(), null));

    verify(sessionRepository, never()).save(any(MeetingSession.class));
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void participantJoinedOpensParticipantSessionInActiveSession() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), participant.mediaIdentity()));

    ParticipantSession saved = savedParticipantSession();
    assertThat(saved.participantId()).isEqualTo(participantId);
    assertThat(saved.sessionId()).isEqualTo(session.id());
    assertThat(saved.joinedAt()).isEqualTo(NOW);
    assertThat(saved.leftAt()).isNull();
  }

  @Test
  void participantJoinedOpensSessionFirstWhenNoneIsActive() {
    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), participant.mediaIdentity()));

    verify(sessionRepository).save(any(MeetingSession.class));
    verify(sessionRepository).save(any(ParticipantSession.class));
  }

  @Test
  void participantJoinedAcceptsGuestIdentity() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), "guest_" + participantId));

    assertThat(savedParticipantSession().participantId()).isEqualTo(participantId);
  }

  @Test
  void participantJoinedDoesNotDuplicateOpenParticipantSession() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));
    when(sessionRepository.findOpenParticipantSession(participantId, session.id()))
        .thenReturn(Optional.of(ParticipantSession.open(participantId, session.id(), EARLIER)));

    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), participant.mediaIdentity()));

    verify(sessionRepository, never()).save(any(ParticipantSession.class));
  }

  @Test
  void participantJoinedIgnoresParticipantOfAnotherMeeting() {
    UUID stranger = UUID.randomUUID();
    when(participantDirectory.findById(stranger))
        .thenReturn(
            Optional.of(
                new ParticipantInfo(
                    stranger, UUID.randomUUID(), null, "Khác", ParticipantRole.GUEST, "guest_" + stranger)));

    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), "guest_" + stranger));

    verifyNoInteractions(sessionRepository);
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"agent-1", "user_not-a-uuid", "admin_00000000-0000-0000-0000-000000000000"})
  void participantJoinedIgnoresUnrecognizedIdentity(String identity) {
    service.handleWebhook(event("participant_joined", meeting.mediaRoomId(), identity));

    verifyNoInteractions(sessionRepository);
  }

  @Test
  void participantJoinedIgnoresUnknownParticipant() {
    service.handleWebhook(
        event("participant_joined", meeting.mediaRoomId(), "user_" + UUID.randomUUID()));

    verifyNoInteractions(sessionRepository);
  }

  @Test
  void participantLeftClosesOpenParticipantSession() {
    ParticipantSession open = ParticipantSession.open(participantId, session.id(), EARLIER);
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));
    when(sessionRepository.findOpenParticipantSession(participantId, session.id()))
        .thenReturn(Optional.of(open));

    service.handleWebhook(event("participant_left", meeting.mediaRoomId(), participant.mediaIdentity()));

    ParticipantSession saved = savedParticipantSession();
    assertThat(saved.id()).isEqualTo(open.id());
    assertThat(saved.leftAt()).isEqualTo(NOW);
    assertThat(saved.joinedAt()).isEqualTo(EARLIER);
  }

  @Test
  void participantLeftDoesNothingWhenNoSessionIsActive() {
    service.handleWebhook(event("participant_left", meeting.mediaRoomId(), participant.mediaIdentity()));

    verify(sessionRepository, never()).save(any(ParticipantSession.class));
  }

  @Test
  void participantLeftDoesNothingWhenParticipantHasNoOpenSession() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    service.handleWebhook(event("participant_left", meeting.mediaRoomId(), participant.mediaIdentity()));

    verify(sessionRepository, never()).save(any(ParticipantSession.class));
  }

  @Test
  void participantLeftIgnoresInvalidIdentity() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    service.handleWebhook(event("participant_left", meeting.mediaRoomId(), "user_not-a-uuid"));

    verify(sessionRepository, never()).save(any(ParticipantSession.class));
  }

  @Test
  void endActiveSessionDeletesMediaRoomThenClosesSession() {
    when(sessionRepository.findActiveForUpdate(meeting.id())).thenReturn(Optional.of(session));

    service.endActiveSession(meeting);

    InOrder order = inOrder(mediaRoom, sessionRepository);
    order.verify(mediaRoom).deleteRoom(meeting.mediaRoomId());
    order.verify(sessionRepository).findActiveForUpdate(meeting.id());
    verify(eventPublisher).publishEvent(new MeetingSessionEndedEvent(meeting.id(), session.id()));
  }

  @Test
  void endActiveSessionStillDeletesRoomWhenNoSessionIsActive() {
    service.endActiveSession(meeting);

    verify(mediaRoom).deleteRoom(meeting.mediaRoomId());
    verifyNoInteractions(eventPublisher);
  }

  @Test
  void findActiveSessionIdReturnsIdOfActiveSession() {
    when(sessionRepository.findActive(meeting.id())).thenReturn(Optional.of(session));

    assertThat(service.findActiveSessionId(meeting.id())).contains(session.id());
  }

  @Test
  void findActiveSessionIdIsEmptyWhenNoSessionIsActive() {
    assertThat(service.findActiveSessionId(meeting.id())).isEmpty();
  }
}
