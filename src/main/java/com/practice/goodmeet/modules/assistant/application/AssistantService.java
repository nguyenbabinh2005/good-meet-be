package com.practice.goodmeet.modules.assistant.application;

import com.practice.goodmeet.modules.breakout.contract.BreakoutRoomLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingInfo;
import com.practice.goodmeet.modules.meeting.contract.MeetingLookup;
import com.practice.goodmeet.modules.meeting.contract.MeetingSettings;
import com.practice.goodmeet.modules.participant.contract.ParticipantDirectory;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AssistantService {

  public record AssistantView(boolean enabled) {}

  public record AgentFlagsView(
      String publicCode,
      boolean captionsEnabled,
      boolean notesEnabled,
      boolean assistantEnabled) {}

  private final MeetingLookup meetingLookup;
  private final MeetingSettings meetingSettings;
  private final ParticipantDirectory participantDirectory;
  private final BreakoutRoomLookup breakoutRoomLookup;

  AssistantService(
      MeetingLookup meetingLookup,
      MeetingSettings meetingSettings,
      ParticipantDirectory participantDirectory,
      BreakoutRoomLookup breakoutRoomLookup) {
    this.breakoutRoomLookup = breakoutRoomLookup;
    this.meetingLookup = meetingLookup;
    this.meetingSettings = meetingSettings;
    this.participantDirectory = participantDirectory;
  }

  public AssistantView setAssistant(String code, UUID hostParticipantId, boolean enabled) {
    MeetingInfo meeting = findMeeting(code);
    participantDirectory.requireHost(meeting.id(), hostParticipantId);
    meetingSettings.update(meeting.id(), null, null, enabled);
    return new AssistantView(enabled);
  }

  public AgentFlagsView agentFlags(String mediaRoomId) {
    MeetingInfo meeting =
        meetingLookup
            .findByMediaRoomId(mediaRoomId)
            .or(
                () ->
                    breakoutRoomLookup
                        .findMeetingIdByMediaRoomId(mediaRoomId)
                        .flatMap(meetingLookup::findById))
            .orElseThrow(
                () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting room not found"));
    return new AgentFlagsView(
        meeting.publicCode(),
        meeting.captionsEnabled(),
        meeting.notesEnabled(),
        meeting.assistantEnabled());
  }

  private MeetingInfo findMeeting(String code) {
    return meetingLookup
        .findByPublicCode(code)
        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Meeting not found"));
  }
}
