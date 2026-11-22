package com.practice.goodmeet.modules.transcript.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataTranscriptRepository extends JpaRepository<TranscriptEntity, UUID> {

  List<TranscriptEntity> findByMeetingIdOrderBySpokenAtAsc(UUID meetingId);

  Optional<TranscriptEntity> findFirstBySessionIdAndParticipantIdOrderBySpokenAtDesc(
      UUID sessionId, UUID participantId);

  List<TranscriptEntity> findBySessionIdOrderBySpokenAtAsc(UUID sessionId);

  Optional<TranscriptEntity> findFirstByMeetingIdOrderBySpokenAtDesc(UUID meetingId);
}
