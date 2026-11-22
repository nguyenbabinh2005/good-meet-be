package com.practice.goodmeet.modules.breakout.application;

import java.time.Instant;
import java.util.UUID;

public interface BreakoutNotifier {

  void roomChanged(UUID participantId, RoomChange change);

  void breakoutChanged(UUID meetingId, BreakoutService.BreakoutChanged event);

  record RoomChange(
      String type,
      UUID breakoutRoomId,
      String roomName,
      String mediaUrl,
      String mediaToken,
      Instant mediaTokenExpiresAt) {}
}
