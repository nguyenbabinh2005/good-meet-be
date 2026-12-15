package com.practice.goodmeet.modules.breakout.infrastructure.websocket;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import com.practice.goodmeet.modules.breakout.application.BreakoutNotifier;
import com.practice.goodmeet.modules.breakout.application.BreakoutService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;

class StompBreakoutNotifierTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
  private final StompBreakoutNotifier notifier = new StompBreakoutNotifier(template);

  @Test
  void roomChangedPublishesToRoomTopicOfParticipant() {
    UUID participantId = UUID.randomUUID();
    BreakoutNotifier.RoomChange change =
        new BreakoutNotifier.RoomChange(
            "BREAKOUT", UUID.randomUUID(), "Nhóm 1", "ws://lk", "jwt", NOW);

    notifier.roomChanged(participantId, change);

    verify(template).convertAndSend("/topic/participants/" + participantId + "/room", change);
    verifyNoMoreInteractions(template);
  }

  @Test
  void breakoutChangedPublishesToBreakoutTopicOfMeeting() {
    UUID meetingId = UUID.randomUUID();
    BreakoutService.BreakoutChanged event = new BreakoutService.BreakoutChanged(meetingId, List.of());

    notifier.breakoutChanged(meetingId, event);

    verify(template).convertAndSend("/topic/meetings/" + meetingId + "/breakout", event);
    verifyNoMoreInteractions(template);
  }
}
