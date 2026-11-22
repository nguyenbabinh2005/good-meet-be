package com.practice.goodmeet.modules.transcript.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TranscriptRepository {

  Transcript save(Transcript transcript);

  List<Transcript> findByMeeting(UUID meetingId);

  Optional<Transcript> findLatest(UUID sessionId, UUID participantId);

  List<Transcript> findBySession(UUID sessionId);

  Optional<UUID> findLatestSessionId(UUID meetingId);
}
