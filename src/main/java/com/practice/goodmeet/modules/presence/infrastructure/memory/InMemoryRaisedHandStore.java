package com.practice.goodmeet.modules.presence.infrastructure.memory;

import com.practice.goodmeet.modules.presence.domain.RaisedHandStore;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Component;

@Component
class InMemoryRaisedHandStore implements RaisedHandStore {

  private final Map<UUID, CopyOnWriteArrayList<UUID>> hands = new ConcurrentHashMap<>();

  @Override
  public boolean raise(UUID meetingId, UUID participantId) {
    return hands.computeIfAbsent(meetingId, id -> new CopyOnWriteArrayList<>()).addIfAbsent(participantId);
  }

  @Override
  public boolean lower(UUID meetingId, UUID participantId) {
    CopyOnWriteArrayList<UUID> raised = hands.get(meetingId);
    return raised != null && raised.remove(participantId);
  }

  @Override
  public List<UUID> findByMeeting(UUID meetingId) {
    CopyOnWriteArrayList<UUID> raised = hands.get(meetingId);
    return raised == null ? List.of() : List.copyOf(raised);
  }

  @Override
  public void clear(UUID meetingId) {
    hands.remove(meetingId);
  }
}
