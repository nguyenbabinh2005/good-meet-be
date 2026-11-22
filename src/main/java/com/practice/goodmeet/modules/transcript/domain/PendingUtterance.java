package com.practice.goodmeet.modules.transcript.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record PendingUtterance(
    UUID meetingId,
    UUID sessionId,
    UUID participantId,
    String speakerName,
    String language,
    List<String> parts,
    Instant firstSpokenAt,
    Instant lastReceivedAt) {

  public static PendingUtterance start(
      UUID meetingId,
      UUID sessionId,
      UUID participantId,
      String speakerName,
      String language,
      String text,
      Instant now) {
    return new PendingUtterance(
        meetingId, sessionId, participantId, speakerName, language, List.of(text), now, now);
  }

  public PendingUtterance append(String text, String newLanguage, Instant now) {
    List<String> merged = new ArrayList<>(parts);
    if (!merged.get(merged.size() - 1).equalsIgnoreCase(text)) {
      merged.add(text);
    }
    return new PendingUtterance(
        meetingId,
        sessionId,
        participantId,
        speakerName,
        newLanguage != null ? newLanguage : language,
        List.copyOf(merged),
        firstSpokenAt,
        now);
  }

  public String content() {
    return String.join(" ", parts);
  }
}
