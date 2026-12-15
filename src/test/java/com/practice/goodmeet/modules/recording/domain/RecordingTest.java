package com.practice.goodmeet.modules.recording.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RecordingTest {

  private static final Instant STARTED = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant ENDED = Instant.parse("2026-01-01T01:00:00Z");
  private static final Instant LATER = Instant.parse("2026-01-01T02:00:00Z");

  private Recording started() {
    return Recording.start(
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        "EG_abc",
        "gm-abcd-efgh/file.mp4",
        STARTED);
  }

  @Test
  void startCreatesRecordingWithoutEndTime() {
    Recording recording = started();

    assertThat(recording.status()).isEqualTo(RecordingStatus.RECORDING);
    assertThat(recording.endedAt()).isNull();
    assertThat(recording.startedAt()).isEqualTo(STARTED);
    assertThat(recording.egressId()).isEqualTo("EG_abc");
    assertThat(recording.fileLocation()).isEqualTo("gm-abcd-efgh/file.mp4");
  }

  @Test
  void endWithCompletedSetsStatusAndEndTime() {
    Recording ended = started().end(RecordingStatus.COMPLETED, ENDED);

    assertThat(ended.status()).isEqualTo(RecordingStatus.COMPLETED);
    assertThat(ended.endedAt()).isEqualTo(ENDED);
  }

  @Test
  void endWithFailedSetsFailedStatus() {
    Recording ended = started().end(RecordingStatus.FAILED, ENDED);

    assertThat(ended.status()).isEqualTo(RecordingStatus.FAILED);
    assertThat(ended.endedAt()).isEqualTo(ENDED);
  }

  @Test
  void endKeepsExistingEndTime() {
    Recording ended = started().end(RecordingStatus.COMPLETED, ENDED);

    Recording endedAgain = ended.end(RecordingStatus.FAILED, LATER);

    assertThat(endedAgain.endedAt()).isEqualTo(ENDED);
    assertThat(endedAgain.status()).isEqualTo(RecordingStatus.FAILED);
  }

  @Test
  void endKeepsIdentityFields() {
    Recording recording = started();

    Recording ended = recording.end(RecordingStatus.COMPLETED, ENDED);

    assertThat(ended.id()).isEqualTo(recording.id());
    assertThat(ended.meetingId()).isEqualTo(recording.meetingId());
    assertThat(ended.sessionId()).isEqualTo(recording.sessionId());
    assertThat(ended.startedByParticipantId()).isEqualTo(recording.startedByParticipantId());
    assertThat(ended.egressId()).isEqualTo(recording.egressId());
    assertThat(ended.fileLocation()).isEqualTo(recording.fileLocation());
    assertThat(ended.startedAt()).isEqualTo(STARTED);
  }
}
