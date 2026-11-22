package com.practice.goodmeet.modules.summary.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "meeting_minutes")
class MeetingMinutesEntity {

  @Id private UUID id;

  @Column(name = "meeting_id", nullable = false)
  private UUID meetingId;

  @Column(name = "session_id", nullable = false)
  private UUID sessionId;

  @Column(name = "status", nullable = false, length = 20)
  private String status;

  @Column(name = "summary_text", columnDefinition = "TEXT")
  private String summaryText;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "content", columnDefinition = "jsonb")
  private Map<String, Object> content;

  @Column(name = "error_message", columnDefinition = "TEXT")
  private String errorMessage;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected MeetingMinutesEntity() {}

  MeetingMinutesEntity(
      UUID id,
      UUID meetingId,
      UUID sessionId,
      String status,
      String summaryText,
      Map<String, Object> content,
      String errorMessage,
      Instant createdAt) {
    this.id = id;
    this.meetingId = meetingId;
    this.sessionId = sessionId;
    this.status = status;
    this.summaryText = summaryText;
    this.content = content;
    this.errorMessage = errorMessage;
    this.createdAt = createdAt;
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

  String getStatus() {
    return status;
  }

  String getSummaryText() {
    return summaryText;
  }

  Map<String, Object> getContent() {
    return content;
  }

  String getErrorMessage() {
    return errorMessage;
  }

  Instant getCreatedAt() {
    return createdAt;
  }
}
