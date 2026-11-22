package com.practice.goodmeet.modules.breakout.contract;

import java.util.Optional;
import java.util.UUID;

public interface BreakoutRoomLookup {

  Optional<UUID> findMeetingIdByMediaRoomId(String mediaRoomId);
}
