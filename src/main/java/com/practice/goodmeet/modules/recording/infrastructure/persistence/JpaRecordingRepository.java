package com.practice.goodmeet.modules.recording.infrastructure.persistence;

import com.practice.goodmeet.modules.recording.domain.Recording;
import com.practice.goodmeet.modules.recording.domain.RecordingRepository;
import com.practice.goodmeet.modules.recording.domain.RecordingStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaRecordingRepository implements RecordingRepository {

  private final SpringDataRecordingRepository repository;

  JpaRecordingRepository(SpringDataRecordingRepository repository) {
    this.repository = repository;
  }

  @Override
  public Recording save(Recording recording) {
    return toDomain(
        repository.save(
            new RecordingEntity(
                recording.id(),
                recording.meetingId(),
                recording.sessionId(),
                recording.startedByParticipantId(),
                recording.egressId(),
                recording.status().name(),
                recording.fileLocation(),
                recording.startedAt(),
                recording.endedAt())));
  }

  @Override
  public Optional<Recording> findByEgressId(String egressId) {
    return repository.findByEgressId(egressId).map(JpaRecordingRepository::toDomain);
  }

  @Override
  public List<Recording> findActive(UUID meetingId) {
    return repository.findByMeetingIdAndStatus(meetingId, RecordingStatus.RECORDING.name()).stream()
        .map(JpaRecordingRepository::toDomain)
        .toList();
  }

  @Override
  public List<Recording> findByMeeting(UUID meetingId) {
    return repository.findByMeetingIdOrderByStartedAtDesc(meetingId).stream()
        .map(JpaRecordingRepository::toDomain)
        .toList();
  }

  private static Recording toDomain(RecordingEntity entity) {
    return new Recording(
        entity.getId(),
        entity.getMeetingId(),
        entity.getSessionId(),
        entity.getStartedByParticipantId(),
        entity.getEgressId(),
        RecordingStatus.valueOf(entity.getStatus()),
        entity.getFileLocation(),
        entity.getStartedAt(),
        entity.getEndedAt());
  }
}
