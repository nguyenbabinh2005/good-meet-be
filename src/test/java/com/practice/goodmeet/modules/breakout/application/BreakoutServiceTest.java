package com.practice.goodmeet.modules.breakout.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.breakout.domain.BreakoutAssignmentStore;
import com.practice.goodmeet.modules.breakout.domain.BreakoutRoom;
import com.practice.goodmeet.modules.breakout.domain.BreakoutRoomRepository;
import com.practice.goodmeet.modules.meeting.contract.MediaRoomAccess;
import com.practice.goodmeet.modules.meeting.contract.MediaToken;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSessionEndedEvent;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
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

class BreakoutServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final BreakoutRoomRepository roomRepository = mock(BreakoutRoomRepository.class);
  private final BreakoutAssignmentStore assignmentStore = mock(BreakoutAssignmentStore.class);
  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final MediaRoomAccess mediaRoomAccess = mock(MediaRoomAccess.class);
  private final BreakoutNotifier notifier = mock(BreakoutNotifier.class);

  private final BreakoutService service =
      new BreakoutService(
          roomRepository,
          assignmentStore,
          meetingLookup,
          participantDirectory,
          mediaRoomAccess,
          notifier,
          Clock.fixed(NOW, ZoneOffset.UTC));

  private final UUID sessionId = UUID.randomUUID();
  private final MeetingInfo meeting =
      new MeetingInfo(
          UUID.randomUUID(),
          CODE,
          "Họp",
          MeetingStatus.ACTIVE,
          null,
          null,
          "meeting-main",
          false,
          false,
          false);
  private final ParticipantInfo host =
      new ParticipantInfo(
          UUID.randomUUID(), meeting.id(), UUID.randomUUID(), "Host", ParticipantRole.HOST, "user_host");
  private final ParticipantInfo member =
      new ParticipantInfo(
          UUID.randomUUID(),
          meeting.id(),
          UUID.randomUUID(),
          "Member",
          ParticipantRole.PARTICIPANT,
          "user_member");
  private final BreakoutRoom room = BreakoutRoom.create(meeting.id(), sessionId, "Nhóm 1", NOW);
  private final MediaToken breakoutToken = new MediaToken("ws://lk", "breakout-jwt", NOW.plusSeconds(600));
  private final MediaToken mainToken = new MediaToken("ws://lk", "main-jwt", NOW.plusSeconds(900));

  @BeforeEach
  void setUp() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.of(sessionId));
    when(roomRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    when(roomRepository.findById(room.id())).thenReturn(Optional.of(room));
    when(roomRepository.findOpenByMeeting(meeting.id())).thenReturn(List.of(room));
    when(participantDirectory.findById(member.id())).thenReturn(Optional.of(member));
    when(participantDirectory.findById(host.id())).thenReturn(Optional.of(host));
    when(participantDirectory.requireMember(meeting.id(), member.id())).thenReturn(member);
    when(participantDirectory.requireMember(meeting.id(), host.id())).thenReturn(host);
    when(mediaRoomAccess.issueToken(room.mediaRoomId(), "user_member", "Member", false))
        .thenReturn(breakoutToken);
    when(mediaRoomAccess.issueToken("meeting-main", "user_member", "Member", false))
        .thenReturn(mainToken);
  }

  private List<BreakoutNotifier.RoomChange> roomChanges(UUID participantId, int times) {
    ArgumentCaptor<BreakoutNotifier.RoomChange> captor =
        ArgumentCaptor.forClass(BreakoutNotifier.RoomChange.class);
    verify(notifier, times(times)).roomChanged(eq(participantId), captor.capture());
    return captor.getAllValues();
  }

  private BreakoutService.BreakoutChanged lastBreakoutChanged() {
    ArgumentCaptor<BreakoutService.BreakoutChanged> captor =
        ArgumentCaptor.forClass(BreakoutService.BreakoutChanged.class);
    verify(notifier).breakoutChanged(eq(meeting.id()), captor.capture());
    return captor.getValue();
  }

  @Test
  void createStoresOpenRoomForActiveSession() {
    BreakoutService.BreakoutRoomView view = service.create(CODE, host.id(), "  Nhóm A ");

    assertThat(view.name()).isEqualTo("Nhóm A");
    assertThat(view.meetingId()).isEqualTo(meeting.id());
    assertThat(view.createdAt()).isEqualTo(NOW);
    ArgumentCaptor<BreakoutRoom> saved = ArgumentCaptor.forClass(BreakoutRoom.class);
    verify(roomRepository).save(saved.capture());
    assertThat(saved.getValue().sessionId()).isEqualTo(sessionId);
    assertThat(saved.getValue().isOpen()).isTrue();
    verify(participantDirectory).requireHost(meeting.id(), host.id());
  }

  @Test
  void createRejectsBlankName() {
    assertStatus(() -> service.create(CODE, host.id(), "   "), HttpStatus.BAD_REQUEST);

    verify(roomRepository, never()).save(any());
  }

  @Test
  void createRejectsNullName() {
    assertStatus(() -> service.create(CODE, host.id(), null), HttpStatus.BAD_REQUEST);

    verify(roomRepository, never()).save(any());
  }

  @Test
  void createFailsWith409WhenMeetingHasNoActiveSession() {
    when(meetingLookup.findActiveSessionId(meeting.id())).thenReturn(Optional.empty());

    assertStatus(() -> service.create(CODE, host.id(), "Nhóm"), HttpStatus.CONFLICT);

    verify(roomRepository, never()).save(any());
  }

  @Test
  void createRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), member.id());

    assertStatus(() -> service.create(CODE, member.id(), "Nhóm"), HttpStatus.FORBIDDEN);

    verify(roomRepository, never()).save(any());
  }

  @Test
  void createFailsWith404WhenMeetingIsUnknown() {
    assertStatus(() -> service.create("gm-none", host.id(), "Nhóm"), HttpStatus.NOT_FOUND);
  }

  @Test
  void roomsListsOpenRoomsWithTheirMembers() {
    when(assignmentStore.findParticipants(room.id()))
        .thenReturn(List.of(member.id(), UUID.randomUUID()));

    List<BreakoutService.BreakoutRoomDetail> rooms = service.rooms(CODE, host.id());

    assertThat(rooms).hasSize(1);
    assertThat(rooms.get(0).id()).isEqualTo(room.id());
    assertThat(rooms.get(0).name()).isEqualTo("Nhóm 1");
    assertThat(rooms.get(0).participants())
        .extracting(BreakoutService.BreakoutMember::participantId, BreakoutService.BreakoutMember::displayName)
        .containsExactly(org.assertj.core.api.Assertions.tuple(member.id(), "Member"));
    verify(participantDirectory).requireHost(meeting.id(), host.id());
  }

  @Test
  void roomsRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), member.id());

    assertStatus(() -> service.rooms(CODE, member.id()), HttpStatus.FORBIDDEN);

    verifyNoInteractions(roomRepository);
  }

  @Test
  void assignMovesParticipantAndSendsBreakoutToken() {
    when(assignmentStore.findParticipants(room.id())).thenReturn(List.of(member.id()));

    service.assign(CODE, host.id(), room.id(), member.id());

    verify(assignmentStore).assign(member.id(), room.id());
    BreakoutNotifier.RoomChange change = roomChanges(member.id(), 1).get(0);
    assertThat(change.type()).isEqualTo("BREAKOUT");
    assertThat(change.breakoutRoomId()).isEqualTo(room.id());
    assertThat(change.roomName()).isEqualTo("Nhóm 1");
    assertThat(change.mediaUrl()).isEqualTo("ws://lk");
    assertThat(change.mediaToken()).isEqualTo("breakout-jwt");
    assertThat(change.mediaTokenExpiresAt()).isEqualTo(breakoutToken.expiresAt());
  }

  @Test
  void assignPublishesUpdatedBreakoutSnapshot() {
    when(assignmentStore.findParticipants(room.id())).thenReturn(List.of(member.id()));

    service.assign(CODE, host.id(), room.id(), member.id());

    BreakoutService.BreakoutChanged changed = lastBreakoutChanged();
    assertThat(changed.meetingId()).isEqualTo(meeting.id());
    assertThat(changed.rooms()).hasSize(1);
    assertThat(changed.rooms().get(0).participants())
        .extracting(BreakoutService.BreakoutMember::participantId)
        .containsExactly(member.id());
  }

  @Test
  void assignGivesModeratorTokenToHostTarget() {
    when(mediaRoomAccess.issueToken(room.mediaRoomId(), "user_host", "Host", true))
        .thenReturn(breakoutToken);

    service.assign(CODE, host.id(), room.id(), host.id());

    verify(mediaRoomAccess).issueToken(room.mediaRoomId(), "user_host", "Host", true);
  }

  @Test
  void assignFailsWith404WhenRoomIsUnknown() {
    assertStatus(
        () -> service.assign(CODE, host.id(), UUID.randomUUID(), member.id()), HttpStatus.NOT_FOUND);

    verify(assignmentStore, never()).assign(any(), any());
  }

  @Test
  void assignFailsWith404WhenRoomBelongsToAnotherMeeting() {
    BreakoutRoom foreign = BreakoutRoom.create(UUID.randomUUID(), sessionId, "Khác", NOW);
    when(roomRepository.findById(foreign.id())).thenReturn(Optional.of(foreign));

    assertStatus(
        () -> service.assign(CODE, host.id(), foreign.id(), member.id()), HttpStatus.NOT_FOUND);

    verify(assignmentStore, never()).assign(any(), any());
  }

  @Test
  void assignFailsWith409WhenRoomIsClosed() {
    when(roomRepository.findById(room.id())).thenReturn(Optional.of(room.closed(NOW)));

    assertStatus(
        () -> service.assign(CODE, host.id(), room.id(), member.id()), HttpStatus.CONFLICT);

    verify(assignmentStore, never()).assign(any(), any());
  }

  @Test
  void assignFailsWith404WhenTargetIsUnknown() {
    assertStatus(
        () -> service.assign(CODE, host.id(), room.id(), UUID.randomUUID()), HttpStatus.NOT_FOUND);

    verify(assignmentStore, never()).assign(any(), any());
  }

  @Test
  void assignFailsWith404WhenTargetBelongsToAnotherMeeting() {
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
                    "guest_x")));

    assertStatus(
        () -> service.assign(CODE, host.id(), room.id(), stranger), HttpStatus.NOT_FOUND);

    verify(assignmentStore, never()).assign(any(), any());
  }

  @Test
  void assignRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), member.id());

    assertStatus(
        () -> service.assign(CODE, member.id(), room.id(), member.id()), HttpStatus.FORBIDDEN);

    verify(assignmentStore, never()).assign(any(), any());
    verifyNoInteractions(notifier);
  }

  @Test
  void returnToMainLetsHostMoveParticipantBackWithMainToken() {
    when(assignmentStore.findRoom(member.id())).thenReturn(Optional.of(room.id()));

    service.returnToMain(CODE, host.id(), room.id(), member.id());

    verify(assignmentStore).unassign(member.id());
    BreakoutNotifier.RoomChange change = roomChanges(member.id(), 1).get(0);
    assertThat(change.type()).isEqualTo("MAIN");
    assertThat(change.breakoutRoomId()).isNull();
    assertThat(change.roomName()).isNull();
    assertThat(change.mediaToken()).isEqualTo("main-jwt");
    lastBreakoutChanged();
  }

  @Test
  void returnToMainLetsParticipantLeaveByThemselves() {
    when(assignmentStore.findRoom(member.id())).thenReturn(Optional.of(room.id()));

    service.returnToMain(CODE, member.id(), room.id(), member.id());

    verify(assignmentStore).unassign(member.id());
  }

  @Test
  void returnToMainRejectsNonHostMovingSomeoneElse() {
    ParticipantInfo other =
        new ParticipantInfo(
            UUID.randomUUID(),
            meeting.id(),
            UUID.randomUUID(),
            "Other",
            ParticipantRole.PARTICIPANT,
            "user_other");
    when(participantDirectory.requireMember(meeting.id(), other.id())).thenReturn(other);
    when(assignmentStore.findRoom(member.id())).thenReturn(Optional.of(room.id()));

    assertStatus(
        () -> service.returnToMain(CODE, other.id(), room.id(), member.id()), HttpStatus.FORBIDDEN);

    verify(assignmentStore, never()).unassign(any());
    verifyNoInteractions(notifier);
  }

  @Test
  void returnToMainFailsWith409WhenParticipantIsNotInAnyRoom() {
    when(assignmentStore.findRoom(member.id())).thenReturn(Optional.empty());

    assertStatus(
        () -> service.returnToMain(CODE, host.id(), room.id(), member.id()), HttpStatus.CONFLICT);

    verify(assignmentStore, never()).unassign(any());
    verifyNoInteractions(notifier);
  }

  @Test
  void returnToMainFailsWith409WhenParticipantIsInAnotherRoom() {
    when(assignmentStore.findRoom(member.id())).thenReturn(Optional.of(UUID.randomUUID()));

    assertStatus(
        () -> service.returnToMain(CODE, host.id(), room.id(), member.id()), HttpStatus.CONFLICT);

    verify(assignmentStore, never()).unassign(any());
  }

  @Test
  void returnToMainFailsWith409WhenRoomIsClosed() {
    when(roomRepository.findById(room.id())).thenReturn(Optional.of(room.closed(NOW)));

    assertStatus(
        () -> service.returnToMain(CODE, host.id(), room.id(), member.id()), HttpStatus.CONFLICT);
  }

  @Test
  void returnToMainRequiresMember() {
    UUID stranger = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireMember(meeting.id(), stranger);

    assertStatus(
        () -> service.returnToMain(CODE, stranger, room.id(), member.id()), HttpStatus.FORBIDDEN);

    verify(assignmentStore, never()).unassign(any());
  }

  @Test
  void closeSendsEveryoneBackToMainThenClosesRoom() {
    when(assignmentStore.findParticipants(room.id())).thenReturn(List.of(member.id()));

    service.close(CODE, host.id(), room.id());

    BreakoutNotifier.RoomChange change = roomChanges(member.id(), 1).get(0);
    assertThat(change.type()).isEqualTo("MAIN");
    assertThat(change.mediaToken()).isEqualTo("main-jwt");
    verify(assignmentStore).clearRoom(room.id());
    verify(mediaRoomAccess).deleteRoom(room.mediaRoomId());
    ArgumentCaptor<BreakoutRoom> saved = ArgumentCaptor.forClass(BreakoutRoom.class);
    verify(roomRepository).save(saved.capture());
    assertThat(saved.getValue().closedAt()).isEqualTo(NOW);
    assertThat(saved.getValue().id()).isEqualTo(room.id());
    lastBreakoutChanged();
  }

  @Test
  void closeSkipsParticipantsThatNoLongerExist() {
    when(assignmentStore.findParticipants(room.id()))
        .thenReturn(List.of(member.id(), UUID.randomUUID()));

    service.close(CODE, host.id(), room.id());

    verify(notifier, times(1)).roomChanged(any(), any());
  }

  @Test
  void closeWorksForEmptyRoom() {
    when(assignmentStore.findParticipants(room.id())).thenReturn(List.of());

    service.close(CODE, host.id(), room.id());

    verify(notifier, never()).roomChanged(any(), any());
    verify(mediaRoomAccess).deleteRoom(room.mediaRoomId());
  }

  @Test
  void closeFailsWith409WhenRoomIsAlreadyClosed() {
    when(roomRepository.findById(room.id())).thenReturn(Optional.of(room.closed(NOW)));

    assertStatus(() -> service.close(CODE, host.id(), room.id()), HttpStatus.CONFLICT);

    verify(mediaRoomAccess, never()).deleteRoom(any());
  }

  @Test
  void closeRequiresHost() {
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), member.id());

    assertStatus(() -> service.close(CODE, member.id(), room.id()), HttpStatus.FORBIDDEN);

    verify(mediaRoomAccess, never()).deleteRoom(any());
  }

  @Test
  void onSessionEndedClosesOpenRoomsOfSessionWithoutNotifying() {
    BreakoutRoom second = BreakoutRoom.create(meeting.id(), sessionId, "Nhóm 2", NOW);
    when(roomRepository.findOpenBySession(sessionId)).thenReturn(List.of(room, second));

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verify(assignmentStore).clearRoom(room.id());
    verify(assignmentStore).clearRoom(second.id());
    verify(mediaRoomAccess).deleteRoom(room.mediaRoomId());
    verify(mediaRoomAccess).deleteRoom(second.mediaRoomId());
    ArgumentCaptor<BreakoutRoom> saved = ArgumentCaptor.forClass(BreakoutRoom.class);
    verify(roomRepository, times(2)).save(saved.capture());
    assertThat(saved.getAllValues()).extracting(BreakoutRoom::closedAt).containsOnly(NOW);
    verifyNoInteractions(notifier);
  }

  @Test
  void onSessionEndedDoesNothingWhenNoRoomIsOpen() {
    when(roomRepository.findOpenBySession(sessionId)).thenReturn(List.of());

    service.onSessionEnded(new MeetingSessionEndedEvent(meeting.id(), sessionId));

    verifyNoInteractions(mediaRoomAccess);
  }

  @Test
  void findMeetingIdByMediaRoomIdReturnsMeetingOfOpenRoom() {
    when(roomRepository.findOpenByMediaRoomId(room.mediaRoomId())).thenReturn(Optional.of(room));

    assertThat(service.findMeetingIdByMediaRoomId(room.mediaRoomId())).contains(meeting.id());
  }

  @Test
  void findMeetingIdByMediaRoomIdIsEmptyForUnknownRoom() {
    assertThat(service.findMeetingIdByMediaRoomId("breakout-unknown")).isEmpty();
  }
}
