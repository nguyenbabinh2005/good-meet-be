package com.practice.goodmeet.modules.transcript.infrastructure.persistence;

import com.practice.goodmeet.modules.transcript.domain.Transcript;
import com.practice.goodmeet.modules.transcript.domain.TranscriptRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaTranscriptRepository implements TranscriptRepository {

  private final SpringDataTranscriptRepository repository;

  JpaTranscriptRepository(SpringDataTranscriptRepository repository) {
    this.repository = repository;
  }

  @Override
  public Transcript save(Transcript transcript) {
    return toDomain(
        repository.save(
            new TranscriptEntity(
                transcript.id(),
                transcript.meetingId(),
                transcript.sessionId(),
                transcript.participantId(),
                transcript.speakerName(),
                transcript.content(),
                transcript.language(),
                transcript.spokenAt())));
  }

  @Override
  public List<Transcript> findByMeeting(UUID meetingId) {
    return repository.findByMeetingIdOrderBySpokenAtAsc(meetingId).stream()
        .map(JpaTranscriptRepository::toDomain)
        .toList();
  }

  @Override
  public Optional<Transcript> findLatest(UUID sessionId, UUID participantId) {
    return repository
        .findFirstBySessionIdAndParticipantIdOrderBySpokenAtDesc(sessionId, participantId)
        .map(JpaTranscriptRepository::toDomain);
  }

  @Override
  public List<Transcript> findBySession(UUID sessionId) {
    return repository.findBySessionIdOrderBySpokenAtAsc(sessionId).stream()
        .map(JpaTranscriptRepository::toDomain)
        .toList();
  }

  @Override
  public Optional<UUID> findLatestSessionId(UUID meetingId) {
    return repository
        .findFirstByMeetingIdOrderBySpokenAtDesc(meetingId)
        .map(TranscriptEntity::getSessionId);
  }

  private static Transcript toDomain(TranscriptEntity entity) {
    return new Transcript(
        entity.getId(),
        entity.getMeetingId(),
        entity.getSessionId(),
        entity.getParticipantId(),
        entity.getSpeakerName(),
        entity.getContent(),
        entity.getLanguage(),
        entity.getSpokenAt());
  }
}
