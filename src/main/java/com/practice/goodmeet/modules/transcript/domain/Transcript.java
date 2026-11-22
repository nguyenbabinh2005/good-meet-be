package com.practice.goodmeet.modules.transcript.domain;

import java.time.Instant;
import java.util.UUID;

public record Transcript(
    UUID id,
    UUID meetingId,
    UUID sessionId,
    UUID participantId,
    String speakerName,
    String content,
    String language,
    Instant spokenAt) {

  public static Transcript create(
      UUID meetingId,
      UUID sessionId,
      UUID participantId,
      String speakerName,
      String content,
      String language,
      Instant spokenAt) {
    return new Transcript(
        UUID.randomUUID(),
        meetingId,
        sessionId,
        participantId,
        speakerName,
        content,
        language,
        spokenAt);
  }
}
