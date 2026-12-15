package com.practice.goodmeet.modules.meeting.infrastructure.websocket;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.practice.goodmeet.modules.meeting.application.MeetingNotifier;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class StompMeetingNotifierTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
  private final StompMeetingNotifier notifier = new StompMeetingNotifier(template);

  @Test
  void waitingRoomChangedPublishesToWaitingRoomTopicOfMeeting() {
    UUID meetingId = UUID.randomUUID();
    MeetingNotifier.WaitingRoomEvent event =
        new MeetingNotifier.WaitingRoomEvent("REQUESTED", UUID.randomUUID(), "Khách", NOW);

    notifier.waitingRoomChanged(meetingId, event);

    verify(template).convertAndSend("/topic/meetings/" + meetingId + "/waiting-room", event);
    verifyNoMoreInteractions(template);
  }

  @Test
  void joinRequestDecidedPublishesToTopicOfRequest() {
    UUID requestId = UUID.randomUUID();
    MeetingNotifier.JoinDecision decision = new MeetingNotifier.JoinDecision(false, null);

    notifier.joinRequestDecided(requestId, decision);

    verify(template).convertAndSend("/topic/join-requests/" + requestId, decision);
    verifyNoMoreInteractions(template);
  }
}
