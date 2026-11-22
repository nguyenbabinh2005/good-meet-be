package com.practice.goodmeet.modules.transcript.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "transcripts")
class TranscriptEntity {

  @Id private UUID id;

  @Column(name = "meeting_id", nullable = false)
  private UUID meetingId;

  @Column(name = "session_id", nullable = false)
  private UUID sessionId;

  @Column(name = "participant_id", nullable = false)
  private UUID participantId;

  @Column(name = "speaker_name", nullable = false, length = 100)
  private String speakerName;

  @Column(name = "content", nullable = false, columnDefinition = "TEXT")
  private String content;

  @Column(name = "language", length = 20)
  private String language;

  @Column(name = "spoken_at", nullable = false)
  private Instant spokenAt;

  protected TranscriptEntity() {}

  TranscriptEntity(
      UUID id,
      UUID meetingId,
      UUID sessionId,
      UUID participantId,
      String speakerName,
      String content,
      String language,
      Instant spokenAt) {
    this.id = id;
    this.meetingId = meetingId;
    this.sessionId = sessionId;
    this.participantId = participantId;
    this.speakerName = speakerName;
    this.content = content;
    this.language = language;
    this.spokenAt = spokenAt;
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

  UUID getParticipantId() {
    return participantId;
  }

  String getSpeakerName() {
    return speakerName;
  }

  String getContent() {
    return content;
  }

  String getLanguage() {
    return language;
  }

  Instant getSpokenAt() {
    return spokenAt;
  }
}
