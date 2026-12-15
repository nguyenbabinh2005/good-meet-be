package com.practice.goodmeet.modules.transcript.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TranscriptTest {

  private static final Instant SPOKEN = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void createKeepsGivenFields() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    UUID participantId = UUID.randomUUID();

    Transcript transcript =
        Transcript.create(meetingId, sessionId, participantId, "An", "Xin chào", "vi", SPOKEN);

    assertThat(transcript.id()).isNotNull();
    assertThat(transcript.meetingId()).isEqualTo(meetingId);
    assertThat(transcript.sessionId()).isEqualTo(sessionId);
    assertThat(transcript.participantId()).isEqualTo(participantId);
    assertThat(transcript.speakerName()).isEqualTo("An");
    assertThat(transcript.content()).isEqualTo("Xin chào");
    assertThat(transcript.language()).isEqualTo("vi");
    assertThat(transcript.spokenAt()).isEqualTo(SPOKEN);
  }

  @Test
  void createAllowsNullLanguage() {
    Transcript transcript =
        Transcript.create(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "An", "hi", null, SPOKEN);

    assertThat(transcript.language()).isNull();
  }

  @Test
  void createGeneratesDistinctIds() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    UUID participantId = UUID.randomUUID();

    Transcript first = Transcript.create(meetingId, sessionId, participantId, "An", "hi", "vi", SPOKEN);
    Transcript second = Transcript.create(meetingId, sessionId, participantId, "An", "hi", "vi", SPOKEN);

    assertThat(first.id()).isNotEqualTo(second.id());
  }
}
