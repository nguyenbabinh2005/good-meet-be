package com.practice.goodmeet.modules.summary.domain;

import java.time.Instant;
import java.util.UUID;

public record MeetingMinutes(
    UUID id,
    UUID meetingId,
    UUID sessionId,
    MinutesStatus status,
    String summaryText,
    MinutesContent content,
    String errorMessage,
    Instant createdAt) {

  private static final int MAX_ERROR_LENGTH = 1000;

  public static MeetingMinutes start(UUID meetingId, UUID sessionId, Instant createdAt) {
    return new MeetingMinutes(
        UUID.randomUUID(),
        meetingId,
        sessionId,
        MinutesStatus.GENERATING,
        null,
        null,
        null,
        createdAt);
  }

  public MeetingMinutes complete(String newSummaryText, MinutesContent newContent) {
    return new MeetingMinutes(
        id,
        meetingId,
        sessionId,
        MinutesStatus.COMPLETED,
        newSummaryText,
        newContent,
        null,
        createdAt);
  }

  public MeetingMinutes fail(String message) {
    String trimmed =
        message == null
            ? "Unknown error"
            : message.length() > MAX_ERROR_LENGTH
                ? message.substring(0, MAX_ERROR_LENGTH)
                : message;
    return new MeetingMinutes(
        id, meetingId, sessionId, MinutesStatus.FAILED, null, null, trimmed, createdAt);
  }
}
