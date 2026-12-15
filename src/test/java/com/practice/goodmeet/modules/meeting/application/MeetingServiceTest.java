package com.practice.goodmeet.modules.meeting.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.identity.contract.UserDirectory;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.meeting.domain.Invitation;
import com.practice.goodmeet.modules.meeting.domain.Meeting;
import com.practice.goodmeet.modules.meeting.domain.MeetingRepository;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class MeetingServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant START = NOW.plusSeconds(3600);
  private static final Instant END = NOW.plusSeconds(7200);
  private static final String CODE = "gm-abcd-efgh";
  private static final String CODE_PATTERN =
      "gm-[a-hjkmnp-z2-9]{4}-[a-hjkmnp-z2-9]{4}";

  private final MeetingRepository meetingRepository = mock(MeetingRepository.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final UserDirectory userDirectory = mock(UserDirectory.class);
  private final SessionService sessionService = mock(SessionService.class);
  private final InvitationMailer invitationMailer = mock(InvitationMailer.class);

  private final MeetingService service =
      new MeetingService(
          meetingRepository,
          participantDirectory,
          userDirectory,
          sessionService,
          invitationMailer,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID userId = UUID.randomUUID();

  @BeforeEach
  void setUp() {
    when(meetingRepository.save(any(Meeting.class))).thenAnswer(call -> call.getArgument(0));
    when(meetingRepository.saveInvitation(any(Invitation.class)))
        .thenAnswer(call -> call.getArgument(0));
  }

  private Meeting existing(Meeting meeting) {
    when(meetingRepository.findByPublicCode(meeting.publicCode())).thenReturn(Optional.of(meeting));
    return meeting;
  }

  private Meeting activeMeeting() {
    return existing(Meeting.instant(CODE, "Họp", NOW));
  }

  private Meeting scheduledMeeting() {
    return existing(Meeting.scheduled(CODE, "Họp tuần", START, END, NOW));
  }

  private Meeting lastSavedMeeting() {
    ArgumentCaptor<Meeting> captor = ArgumentCaptor.forClass(Meeting.class);
    verify(meetingRepository).save(captor.capture());
    return captor.getValue();
  }

  @Test
  void createStartsActiveMeetingAndJoinsCreatorAsHost() {
    MeetingInfo info = service.create(userId, "An", "  Họp nhanh ");

    assertThat(info.status()).isEqualTo(MeetingStatus.ACTIVE);
    assertThat(info.title()).isEqualTo("Họp nhanh");
    assertThat(info.scheduledStartAt()).isNull();
    assertThat(info.scheduledEndAt()).isNull();
    assertThat(info.publicCode()).matches(CODE_PATTERN);
    verify(participantDirectory).join(info.id(), userId, "An", ParticipantRole.HOST);
  }

  @Test
  void createRejectsBlankTitle() {
    assertStatus(() -> service.create(userId, "An", "   "), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void createRejectsNullTitle() {
    assertStatus(() -> service.create(userId, "An", null), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleCreatesScheduledMeetingAndJoinsCreatorAsHost() {
    MeetingInfo info = service.schedule(userId, "An", "Họp tuần", START, END);

    assertThat(info.status()).isEqualTo(MeetingStatus.SCHEDULED);
    assertThat(info.scheduledStartAt()).isEqualTo(START);
    assertThat(info.scheduledEndAt()).isEqualTo(END);
    assertThat(info.publicCode()).matches(CODE_PATTERN);
    verify(participantDirectory).join(info.id(), userId, "An", ParticipantRole.HOST);
  }

  @Test
  void scheduleRejectsMissingStart() {
    assertStatus(() -> service.schedule(userId, "An", "Họp", null, END), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleRejectsMissingEnd() {
    assertStatus(() -> service.schedule(userId, "An", "Họp", START, null), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleRejectsEndNotAfterStart() {
    assertStatus(() -> service.schedule(userId, "An", "Họp", START, START), HttpStatus.BAD_REQUEST);
    assertStatus(
        () -> service.schedule(userId, "An", "Họp", END, START), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleRejectsStartInThePast() {
    assertStatus(
        () -> service.schedule(userId, "An", "Họp", NOW.minusSeconds(1), END),
        HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleRejectsStartEqualToNow() {
    assertStatus(
        () -> service.schedule(userId, "An", "Họp", NOW, END), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void scheduleRejectsBlankTitle() {
    assertStatus(
        () -> service.schedule(userId, "An", " ", START, END), HttpStatus.BAD_REQUEST);

    verifyNoInteractions(meetingRepository, participantDirectory);
  }

  @Test
  void rescheduleUpdatesTimesOfScheduledMeeting() {
    Meeting meeting = scheduledMeeting();
    Instant newStart = START.plusSeconds(86400);
    Instant newEnd = END.plusSeconds(86400);

    MeetingInfo info = service.reschedule(CODE, userId, newStart, newEnd);

    assertThat(info.scheduledStartAt()).isEqualTo(newStart);
    assertThat(info.scheduledEndAt()).isEqualTo(newEnd);
    assertThat(info.status()).isEqualTo(MeetingStatus.SCHEDULED);
    verify(participantDirectory).requireHostByUser(meeting.id(), userId);
    assertThat(lastSavedMeeting().scheduledStartAt()).isEqualTo(newStart);
  }

  @Test
  void rescheduleNormalizesCode() {
    scheduledMeeting();

    MeetingInfo info = service.reschedule("  GM-ABCD-EFGH ", userId, START, END);

    assertThat(info.publicCode()).isEqualTo(CODE);
  }

  @Test
  void rescheduleRejectsMeetingThatIsNotScheduled() {
    activeMeeting();

    assertStatus(() -> service.reschedule(CODE, userId, START, END), HttpStatus.CONFLICT);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void rescheduleRejectsInvalidSchedule() {
    scheduledMeeting();

    assertStatus(() -> service.reschedule(CODE, userId, END, START), HttpStatus.BAD_REQUEST);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void rescheduleRequiresHost() {
    Meeting meeting = scheduledMeeting();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHostByUser(meeting.id(), userId);

    assertStatus(() -> service.reschedule(CODE, userId, START, END), HttpStatus.FORBIDDEN);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void rescheduleFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.reschedule("gm-none", userId, START, END), HttpStatus.NOT_FOUND);
  }

  @Test
  void cancelMarksScheduledMeetingCancelled() {
    scheduledMeeting();

    MeetingInfo info = service.cancel(CODE, userId);

    assertThat(info.status()).isEqualTo(MeetingStatus.CANCELLED);
    assertThat(lastSavedMeeting().status()).isEqualTo(MeetingStatus.CANCELLED);
  }

  @Test
  void cancelRejectsMeetingThatIsNotScheduled() {
    activeMeeting();

    assertStatus(() -> service.cancel(CODE, userId), HttpStatus.CONFLICT);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void inviteSavesInvitationAndSendsMailWithNormalizedEmail() {
    Meeting meeting = scheduledMeeting();

    MeetingService.InvitationView view = service.invite(CODE, userId, "  Guest@Example.COM ");

    assertThat(view.email()).isEqualTo("guest@example.com");
    assertThat(view.createdAt()).isEqualTo(NOW);
    verify(invitationMailer).send("guest@example.com", "Họp tuần", CODE, START, END);
    verify(participantDirectory).requireHostByUser(meeting.id(), userId);
  }

  @Test
  void inviteToInstantMeetingSendsMailWithoutSchedule() {
    activeMeeting();

    service.invite(CODE, userId, "a@x.com");

    verify(invitationMailer).send("a@x.com", "Họp", CODE, null, null);
  }

  @Test
  void inviteExistingEmailDoesNotSaveOrSendMailAgain() {
    Meeting meeting = activeMeeting();
    Invitation existing = Invitation.of(meeting.id(), "a@x.com", NOW);
    when(meetingRepository.findInvitationByEmail(meeting.id(), "a@x.com"))
        .thenReturn(Optional.of(existing));

    MeetingService.InvitationView view = service.invite(CODE, userId, " A@X.com ");

    assertThat(view.id()).isEqualTo(existing.id());
    verify(meetingRepository, never()).saveInvitation(any(Invitation.class));
    verifyNoInteractions(invitationMailer);
  }

  @Test
  void inviteRejectsClosedMeeting() {
    existing(Meeting.instant(CODE, "Họp", NOW).ended());

    assertStatus(() -> service.invite(CODE, userId, "a@x.com"), HttpStatus.CONFLICT);

    verify(meetingRepository, never()).saveInvitation(any(Invitation.class));
    verifyNoInteractions(invitationMailer);
  }

  @Test
  void invitationsReturnsViewsOfMeeting() {
    Meeting meeting = activeMeeting();
    Invitation first = Invitation.of(meeting.id(), "a@x.com", NOW);
    Invitation second = Invitation.of(meeting.id(), "b@x.com", NOW);
    when(meetingRepository.findInvitations(meeting.id())).thenReturn(List.of(first, second));

    List<MeetingService.InvitationView> views = service.invitations(CODE, userId);

    assertThat(views)
        .extracting(MeetingService.InvitationView::email)
        .containsExactly("a@x.com", "b@x.com");
    verify(participantDirectory).requireHostByUser(meeting.id(), userId);
  }

  @Test
  void removeInvitationDeletesFoundInvitation() {
    Meeting meeting = activeMeeting();
    Invitation invitation = Invitation.of(meeting.id(), "a@x.com", NOW);
    when(meetingRepository.findInvitation(meeting.id(), invitation.id()))
        .thenReturn(Optional.of(invitation));

    service.removeInvitation(CODE, userId, invitation.id());

    verify(meetingRepository).deleteInvitation(invitation.id());
  }

  @Test
  void removeInvitationFailsWith404WhenInvitationIsUnknown() {
    activeMeeting();

    assertStatus(
        () -> service.removeInvitation(CODE, userId, UUID.randomUUID()), HttpStatus.NOT_FOUND);

    verify(meetingRepository, never()).deleteInvitation(any());
  }

  @Test
  void getReturnsPublicViewOfMeeting() {
    Meeting meeting = existing(scheduledWithFlags());

    MeetingService.MeetingView view = service.get(" GM-ABCD-EFGH ");

    assertThat(view.publicCode()).isEqualTo(meeting.publicCode());
    assertThat(view.title()).isEqualTo("Họp tuần");
    assertThat(view.status()).isEqualTo(MeetingStatus.SCHEDULED);
    assertThat(view.scheduledStartAt()).isEqualTo(START);
    assertThat(view.scheduledEndAt()).isEqualTo(END);
    assertThat(view.notesEnabled()).isTrue();
    assertThat(view.assistantEnabled()).isFalse();
    assertThat(view.createdAt()).isEqualTo(NOW);
  }

  private Meeting scheduledWithFlags() {
    return Meeting.scheduled(CODE, "Họp tuần", START, END, NOW).withSettings(null, true, false);
  }

  @Test
  void getFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.get("gm-none"), HttpStatus.NOT_FOUND);
  }

  private void givenMyMeetings(Meeting hostedLater, Meeting hostedAndInvited, Meeting invitedOnly) {
    when(userDirectory.findEmail(userId)).thenReturn(Optional.of("an@x.com"));
    when(participantDirectory.findHostedMeetingIds(userId))
        .thenReturn(List.of(hostedLater.id(), hostedAndInvited.id()));
    when(meetingRepository.findInvitationsByEmail("an@x.com"))
        .thenReturn(
            List.of(
                Invitation.of(hostedAndInvited.id(), "an@x.com", NOW),
                Invitation.of(invitedOnly.id(), "an@x.com", NOW)));
    List<Meeting> all = List.of(hostedLater, hostedAndInvited, invitedOnly);
    when(meetingRepository.findByIds(any()))
        .thenAnswer(
            call -> {
              Collection<UUID> ids = call.getArgument(0);
              return all.stream().filter(meeting -> ids.contains(meeting.id())).toList();
            });
  }

  @Test
  void myMeetingsMergesHostedAndInvitedWithHostRelationWinning() {
    Meeting hostedLater =
        Meeting.scheduled("gm-aaaa-aaaa", "A", NOW.plusSeconds(172800), NOW.plusSeconds(176400), NOW);
    Meeting hostedAndInvited = Meeting.instant("gm-bbbb-bbbb", "B", NOW);
    Meeting invitedOnly =
        Meeting.scheduled("gm-cccc-cccc", "C", NOW.plusSeconds(86400), NOW.plusSeconds(90000), NOW);
    givenMyMeetings(hostedLater, hostedAndInvited, invitedOnly);

    List<MeetingService.MyMeetingView> views = service.myMeetings(userId, null);

    assertThat(views)
        .extracting(MeetingService.MyMeetingView::publicCode, MeetingService.MyMeetingView::relation)
        .containsExactly(
            org.assertj.core.api.Assertions.tuple("gm-aaaa-aaaa", MeetingService.Relation.HOST),
            org.assertj.core.api.Assertions.tuple("gm-cccc-cccc", MeetingService.Relation.INVITED),
            org.assertj.core.api.Assertions.tuple("gm-bbbb-bbbb", MeetingService.Relation.HOST));
  }

  @Test
  void myMeetingsFiltersByStatus() {
    Meeting hostedLater =
        Meeting.scheduled("gm-aaaa-aaaa", "A", NOW.plusSeconds(172800), NOW.plusSeconds(176400), NOW);
    Meeting hostedAndInvited = Meeting.instant("gm-bbbb-bbbb", "B", NOW);
    Meeting invitedOnly =
        Meeting.scheduled("gm-cccc-cccc", "C", NOW.plusSeconds(86400), NOW.plusSeconds(90000), NOW);
    givenMyMeetings(hostedLater, hostedAndInvited, invitedOnly);

    List<MeetingService.MyMeetingView> scheduled = service.myMeetings(userId, MeetingStatus.SCHEDULED);
    List<MeetingService.MyMeetingView> active = service.myMeetings(userId, MeetingStatus.ACTIVE);
    List<MeetingService.MyMeetingView> ended = service.myMeetings(userId, MeetingStatus.ENDED);

    assertThat(scheduled)
        .extracting(MeetingService.MyMeetingView::publicCode)
        .containsExactly("gm-aaaa-aaaa", "gm-cccc-cccc");
    assertThat(active)
        .extracting(MeetingService.MyMeetingView::publicCode)
        .containsExactly("gm-bbbb-bbbb");
    assertThat(ended).isEmpty();
  }

  @Test
  void myMeetingsFailsWith404WhenUserIsUnknown() {
    when(userDirectory.findEmail(userId)).thenReturn(Optional.empty());

    assertStatus(() -> service.myMeetings(userId, null), HttpStatus.NOT_FOUND);
  }

  @Test
  void myMeetingsIsEmptyWhenUserHasNothing() {
    when(userDirectory.findEmail(userId)).thenReturn(Optional.of("an@x.com"));
    when(meetingRepository.findByIds(any())).thenReturn(List.of());

    assertThat(service.myMeetings(userId, null)).isEmpty();
  }

  @Test
  void endSessionRequiresHostAndEndsActiveSession() {
    Meeting meeting = activeMeeting();
    UUID participantId = UUID.randomUUID();

    service.endSession(CODE, participantId);

    verify(participantDirectory).requireHost(meeting.id(), participantId);
    verify(sessionService).endActiveSession(meeting);
  }

  @Test
  void endSessionDoesNothingWhenCallerIsNotHost() {
    Meeting meeting = activeMeeting();
    UUID participantId = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), participantId);

    assertStatus(() -> service.endSession(CODE, participantId), HttpStatus.FORBIDDEN);

    verifyNoInteractions(sessionService);
  }

  @Test
  void endEndsSessionAndMarksMeetingEnded() {
    Meeting meeting = activeMeeting();

    MeetingInfo info = service.end(CODE, UUID.randomUUID());

    assertThat(info.status()).isEqualTo(MeetingStatus.ENDED);
    verify(sessionService).endActiveSession(meeting);
    assertThat(lastSavedMeeting().status()).isEqualTo(MeetingStatus.ENDED);
  }

  @Test
  void endIsIdempotentWhenMeetingAlreadyEnded() {
    existing(Meeting.instant(CODE, "Họp", NOW).ended());

    MeetingInfo info = service.end(CODE, UUID.randomUUID());

    assertThat(info.status()).isEqualTo(MeetingStatus.ENDED);
    verifyNoInteractions(sessionService);
    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void endRejectsCancelledMeeting() {
    existing(Meeting.scheduled(CODE, "Họp", START, END, NOW).cancelled());

    assertStatus(() -> service.end(CODE, UUID.randomUUID()), HttpStatus.CONFLICT);

    verifyNoInteractions(sessionService);
  }

  @Test
  void requireHostMeetingFailsWith404WhenMeetingIsUnknown() {
    assertStatus(
        () -> service.requireHostMeeting("gm-none", UUID.randomUUID()), HttpStatus.NOT_FOUND);
  }

  @Test
  void findByPublicCodeNormalizesCodeAndMapsInfo() {
    Meeting meeting = activeMeeting();

    Optional<MeetingInfo> info = service.findByPublicCode("  GM-ABCD-EFGH ");

    assertThat(info).isPresent();
    assertThat(info.get().id()).isEqualTo(meeting.id());
    assertThat(info.get().mediaRoomId()).isEqualTo(meeting.mediaRoomId());
  }

  @Test
  void findByIdMapsInfo() {
    Meeting meeting = Meeting.instant(CODE, "Họp", NOW);
    when(meetingRepository.findById(meeting.id())).thenReturn(Optional.of(meeting));

    assertThat(service.findById(meeting.id())).get().extracting(MeetingInfo::title).isEqualTo("Họp");
  }

  @Test
  void findByMediaRoomIdMapsInfo() {
    Meeting meeting = Meeting.instant(CODE, "Họp", NOW);
    when(meetingRepository.findByMediaRoomId(meeting.mediaRoomId()))
        .thenReturn(Optional.of(meeting));

    assertThat(service.findByMediaRoomId(meeting.mediaRoomId()))
        .get()
        .extracting(MeetingInfo::publicCode)
        .isEqualTo(CODE);
  }

  @Test
  void findByIdIsEmptyWhenMeetingIsUnknown() {
    assertThat(service.findById(UUID.randomUUID())).isEmpty();
  }

  @Test
  void findActiveSessionIdDelegatesToSessionService() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    when(sessionService.findActiveSessionId(meetingId)).thenReturn(Optional.of(sessionId));

    assertThat(service.findActiveSessionId(meetingId)).contains(sessionId);
  }

  @Test
  void updateChangesOnlyProvidedFlags() {
    Meeting meeting = Meeting.instant(CODE, "Họp", NOW).withSettings(null, true, null);
    when(meetingRepository.findById(meeting.id())).thenReturn(Optional.of(meeting));

    service.update(meeting.id(), true, null, false);

    Meeting saved = lastSavedMeeting();
    assertThat(saved.captionsEnabled()).isTrue();
    assertThat(saved.notesEnabled()).isTrue();
    assertThat(saved.assistantEnabled()).isFalse();
  }

  @Test
  void updateFailsWith404WhenMeetingIsUnknown() {
    assertStatus(
        () -> service.update(UUID.randomUUID(), true, true, true), HttpStatus.NOT_FOUND);

    verify(meetingRepository, never()).save(any(Meeting.class));
  }

  @Test
  void normalizeCodeStripsAndLowercases() {
    assertThat(MeetingService.normalizeCode("  GM-ABCD-Efgh ")).isEqualTo("gm-abcd-efgh");
  }

  @Test
  void normalizeCodeOfNullIsEmpty() {
    assertThat(MeetingService.normalizeCode(null)).isEmpty();
  }
}
