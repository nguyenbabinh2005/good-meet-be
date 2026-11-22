package com.practice.goodmeet.modules.transcript.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PendingUtteranceStore {

  void append(PendingUtterance fragment);

  List<PendingUtterance> removeIdle(Instant cutoff);

  List<PendingUtterance> removeByMeeting(UUID meetingId);
}
