package com.practice.goodmeet.modules.recording.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "recordings")
class RecordingEntity {

  @Id private UUID id;

  @Column(name = "meeting_id", nullable = false)
  private UUID meetingId;

  @Column(name = "session_id", nullable = false)
  private UUID sessionId;

  @Column(name = "started_by_participant_id", nullable = false)
  private UUID startedByParticipantId;

  @Column(name = "egress_id", nullable = false, length = 100)
  private String egressId;

  @Column(name = "status", nullable = false, length = 20)
  private String status;

  @Column(name = "file_location", nullable = false, length = 500)
  private String fileLocation;

  @Column(name = "started_at", nullable = false)
  private Instant startedAt;

  @Column(name = "ended_at")
  private Instant endedAt;

  protected RecordingEntity() {}

  RecordingEntity(
      UUID id,
      UUID meetingId,
      UUID sessionId,
      UUID startedByParticipantId,
      String egressId,
      String status,
      String fileLocation,
      Instant startedAt,
      Instant endedAt) {
    this.id = id;
    this.meetingId = meetingId;
    this.sessionId = sessionId;
    this.startedByParticipantId = startedByParticipantId;
    this.egressId = egressId;
    this.status = status;
    this.fileLocation = fileLocation;
    this.startedAt = startedAt;
    this.endedAt = endedAt;
  }

  UUID getId() {
    return id;
  }

  UUID getMeetingId() {
    return meetingId;
  }

  UUID getSessionId() {
    return sessionId;
  }

  UUID getStartedByParticipantId() {
    return startedByParticipantId;
  }

  String getEgressId() {
    return egressId;
  }

  String getStatus() {
    return status;
  }

  String getFileLocation() {
    return fileLocation;
  }

  Instant getStartedAt() {
    return startedAt;
  }

  Instant getEndedAt() {
    return endedAt;
  }
}
