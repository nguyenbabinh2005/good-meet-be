package com.practice.goodmeet.modules.presence.domain;

import java.util.List;
import java.util.UUID;

public interface RaisedHandStore {

  boolean raise(UUID meetingId, UUID participantId);

  boolean lower(UUID meetingId, UUID participantId);

  List<UUID> findByMeeting(UUID meetingId);

  void clear(UUID meetingId);
}
