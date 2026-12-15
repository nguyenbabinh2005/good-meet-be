package com.practice.goodmeet.modules.meeting.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.meeting.domain.Meeting;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class RoomAdminServiceTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
  private static final String CODE = "gm-abcd-efgh";

  private final MeetingService meetingService = mock(MeetingService.class);
  private final MediaRoom mediaRoom = mock(MediaRoom.class);
  private final RoomAdminService service = new RoomAdminService(meetingService, mediaRoom);

  private final Meeting meeting = Meeting.instant(CODE, "Họp", NOW);
  private final UUID hostId = UUID.randomUUID();

  @Test
  void listParticipantsReturnsParticipantsOfMediaRoom() {
    when(meetingService.requireHostMeeting(CODE, hostId)).thenReturn(meeting);
    List<MediaRoom.RoomParticipant> participants =
        List.of(
            new MediaRoom.RoomParticipant(
                "user_a", "An", List.of(new MediaRoom.Track("TR_1", "AUDIO", false))));
    when(mediaRoom.listParticipants(meeting.mediaRoomId())).thenReturn(participants);

    assertThat(service.listParticipants(CODE, hostId)).isEqualTo(participants);
  }

  @Test
  void kickRemovesParticipantFromMediaRoom() {
    when(meetingService.requireHostMeeting(CODE, hostId)).thenReturn(meeting);

    service.kick(CODE, hostId, "user_a");

    verify(mediaRoom).removeParticipant(meeting.mediaRoomId(), "user_a");
  }

  @Test
  void muteMutesTrackInMediaRoom() {
    when(meetingService.requireHostMeeting(CODE, hostId)).thenReturn(meeting);

    service.mute(CODE, hostId, "user_a", "TR_1");

    verify(mediaRoom).muteTrack(meeting.mediaRoomId(), "user_a", "TR_1");
  }

  @Test
  void operationsDoNotReachMediaRoomWhenCallerIsNotHost() {
    when(meetingService.requireHostMeeting(CODE, hostId))
        .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN));

    assertStatus(() -> service.listParticipants(CODE, hostId), HttpStatus.FORBIDDEN);
    assertStatus(() -> service.kick(CODE, hostId, "user_a"), HttpStatus.FORBIDDEN);
    assertStatus(() -> service.mute(CODE, hostId, "user_a", "TR_1"), HttpStatus.FORBIDDEN);

    verifyNoInteractions(mediaRoom);
  }
}
