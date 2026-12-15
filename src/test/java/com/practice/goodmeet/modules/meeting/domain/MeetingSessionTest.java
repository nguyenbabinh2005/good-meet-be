package com.practice.goodmeet.modules.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MeetingSessionTest {

  private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant END = Instant.parse("2026-01-01T01:00:00Z");

  @Test
  void openCreatesActiveSessionWithoutEndTime() {
    UUID meetingId = UUID.randomUUID();

    MeetingSession session = MeetingSession.open(meetingId, START);

    assertThat(session.id()).isNotNull();
    assertThat(session.meetingId()).isEqualTo(meetingId);
    assertThat(session.status()).isEqualTo(MeetingSession.Status.ACTIVE);
    assertThat(session.startedAt()).isEqualTo(START);
    assertThat(session.endedAt()).isNull();
  }

  @Test
  void endMarksSessionEndedAndKeepsStartedAt() {
    MeetingSession session = MeetingSession.open(UUID.randomUUID(), START);

    MeetingSession ended = session.end(END);

    assertThat(ended.id()).isEqualTo(session.id());
    assertThat(ended.meetingId()).isEqualTo(session.meetingId());
    assertThat(ended.status()).isEqualTo(MeetingSession.Status.ENDED);
    assertThat(ended.startedAt()).isEqualTo(START);
    assertThat(ended.endedAt()).isEqualTo(END);
  }
}
