package com.practice.goodmeet.modules.transcript.infrastructure.memory;

import com.practice.goodmeet.modules.transcript.domain.PendingUtterance;
import com.practice.goodmeet.modules.transcript.domain.PendingUtteranceStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
class InMemoryPendingUtteranceStore implements PendingUtteranceStore {

  private final Map<UUID, PendingUtterance> bySpeaker = new ConcurrentHashMap<>();

  @Override
  public void append(PendingUtterance fragment) {
    bySpeaker.merge(
        fragment.participantId(),
        fragment,
        (existing, next) ->
            existing.append(next.content(), next.language(), next.lastReceivedAt()));
  }

  @Override
  public List<PendingUtterance> removeIdle(Instant cutoff) {
    List<PendingUtterance> removed = new ArrayList<>();
    for (Map.Entry<UUID, PendingUtterance> entry : bySpeaker.entrySet()) {
      PendingUtterance utterance = entry.getValue();
      if (utterance.lastReceivedAt().isBefore(cutoff)
          && bySpeaker.remove(entry.getKey(), utterance)) {
        removed.add(utterance);
      }
    }
    return removed;
  }

  @Override
  public List<PendingUtterance> removeByMeeting(UUID meetingId) {
    List<PendingUtterance> removed = new ArrayList<>();
    for (Map.Entry<UUID, PendingUtterance> entry : bySpeaker.entrySet()) {
      PendingUtterance utterance = entry.getValue();
      if (utterance.meetingId().equals(meetingId) && bySpeaker.remove(entry.getKey(), utterance)) {
        removed.add(utterance);
      }
    }
    return removed;
  }
}
