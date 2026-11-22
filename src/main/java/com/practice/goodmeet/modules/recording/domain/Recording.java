package com.practice.goodmeet.modules.recording.domain;

import java.time.Instant;
import java.util.UUID;

public record Recording(
    UUID id,
    UUID meetingId,
    UUID sessionId,
    UUID startedByParticipantId,
    String egressId,
    RecordingStatus status,
    String fileLocation,
    Instant startedAt,
    Instant endedAt) {

  public static Recording start(
      UUID id,
      UUID meetingId,
      UUID sessionId,
      UUID startedByParticipantId,
      String egressId,
      String fileLocation,
      Instant startedAt) {
    return new Recording(
        id,
        meetingId,
        sessionId,
        startedByParticipantId,
        egressId,
        RecordingStatus.RECORDING,
        fileLocation,
        startedAt,
        null);
  }

  public Recording end(RecordingStatus finalStatus, Instant at) {
    return new Recording(
        id,
        meetingId,
        sessionId,
        startedByParticipantId,
        egressId,
        finalStatus,
        fileLocation,
        startedAt,
        endedAt == null ? at : endedAt);
  }
}
