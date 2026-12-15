package com.practice.goodmeet.modules.assistant.application;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.practice.goodmeet.modules.breakout.contract.BreakoutRoomLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSettings;
import com.practice.goodmeet.modules.meeting.contract.MeetingStatus;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AssistantServiceTest {

  private static final String CODE = "gm-abcd-efgh";

  private final MeetingLookup meetingLookup = mock(MeetingLookup.class);
  private final MeetingSettings meetingSettings = mock(MeetingSettings.class);
  private final ParticipantDirectory participantDirectory = mock(ParticipantDirectory.class);
  private final BreakoutRoomLookup breakoutRoomLookup = mock(BreakoutRoomLookup.class);

  private final AssistantService service =
      new AssistantService(meetingLookup, meetingSettings, participantDirectory, breakoutRoomLookup);

  private final MeetingInfo meeting =
      new MeetingInfo(
          UUID.randomUUID(),
          CODE,
          "Họp",
          MeetingStatus.ACTIVE,
          null,
          null,
          "meeting-x",
          true,
          true,
          false);

  @Test
  void setAssistantUpdatesOnlyAssistantFlagForHost() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    UUID hostId = UUID.randomUUID();

    AssistantService.AssistantView view = service.setAssistant(CODE, hostId, true);

    assertThat(view.enabled()).isTrue();
    verify(participantDirectory).requireHost(meeting.id(), hostId);
    verify(meetingSettings).update(meeting.id(), null, null, true);
  }

  @Test
  void setAssistantCanDisable() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));

    AssistantService.AssistantView view = service.setAssistant(CODE, UUID.randomUUID(), false);

    assertThat(view.enabled()).isFalse();
    verify(meetingSettings).update(meeting.id(), null, null, false);
  }

  @Test
  void setAssistantRequiresHost() {
    when(meetingLookup.findByPublicCode(CODE)).thenReturn(Optional.of(meeting));
    UUID participantId = UUID.randomUUID();
    doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN))
        .when(participantDirectory)
        .requireHost(meeting.id(), participantId);

    assertStatus(() -> service.setAssistant(CODE, participantId, true), HttpStatus.FORBIDDEN);

    verifyNoInteractions(meetingSettings);
  }

  @Test
  void setAssistantFailsWith404WhenMeetingIsUnknown() {
    assertStatus(
        () -> service.setAssistant("gm-none", UUID.randomUUID(), true), HttpStatus.NOT_FOUND);

    verifyNoInteractions(meetingSettings);
  }

  @Test
  void agentFlagsOfMainRoomComeFromMeeting() {
    when(meetingLookup.findByMediaRoomId("meeting-x")).thenReturn(Optional.of(meeting));

    AssistantService.AgentFlagsView flags = service.agentFlags("meeting-x");

    assertThat(flags.publicCode()).isEqualTo(CODE);
    assertThat(flags.captionsEnabled()).isTrue();
    assertThat(flags.notesEnabled()).isTrue();
    assertThat(flags.assistantEnabled()).isFalse();
    verifyNoInteractions(breakoutRoomLookup);
  }

  @Test
  void agentFlagsOfBreakoutRoomComeFromParentMeeting() {
    when(meetingLookup.findByMediaRoomId("breakout-1")).thenReturn(Optional.empty());
    when(breakoutRoomLookup.findMeetingIdByMediaRoomId("breakout-1"))
        .thenReturn(Optional.of(meeting.id()));
    when(meetingLookup.findById(meeting.id())).thenReturn(Optional.of(meeting));

    AssistantService.AgentFlagsView flags = service.agentFlags("breakout-1");

    assertThat(flags.publicCode()).isEqualTo(CODE);
    assertThat(flags.notesEnabled()).isTrue();
  }

  @Test
  void agentFlagsFailWith404ForUnknownRoom() {
    assertStatus(() -> service.agentFlags("nope"), HttpStatus.NOT_FOUND);
  }

  @Test
  void agentFlagsFailWith404WhenBreakoutMeetingNoLongerExists() {
    when(breakoutRoomLookup.findMeetingIdByMediaRoomId("breakout-1"))
        .thenReturn(Optional.of(meeting.id()));

    assertStatus(() -> service.agentFlags("breakout-1"), HttpStatus.NOT_FOUND);
  }
}
