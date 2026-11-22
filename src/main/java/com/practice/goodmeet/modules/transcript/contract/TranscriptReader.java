package com.practice.goodmeet.modules.transcript.contract;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TranscriptReader {

  Optional<UUID> findLatestSessionId(UUID meetingId);

  List<TranscriptLine> findBySession(UUID sessionId);
}
