package com.practice.goodmeet.modules.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ParticipantSessionTest {

  private static final Instant JOINED = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant LEFT = Instant.parse("2026-01-01T00:30:00Z");

  @Test
  void openCreatesSessionWithoutLeaveTime() {
    UUID participantId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();

    ParticipantSession session = ParticipantSession.open(participantId, sessionId, JOINED);

    assertThat(session.id()).isNotNull();
    assertThat(session.participantId()).isEqualTo(participantId);
    assertThat(session.sessionId()).isEqualTo(sessionId);
    assertThat(session.joinedAt()).isEqualTo(JOINED);
    assertThat(session.leftAt()).isNull();
  }

  @Test
  void closeSetsLeaveTimeAndKeepsOtherFields() {
    ParticipantSession session =
        ParticipantSession.open(UUID.randomUUID(), UUID.randomUUID(), JOINED);

    ParticipantSession closed = session.close(LEFT);

    assertThat(closed.id()).isEqualTo(session.id());
    assertThat(closed.participantId()).isEqualTo(session.participantId());
    assertThat(closed.sessionId()).isEqualTo(session.sessionId());
    assertThat(closed.joinedAt()).isEqualTo(JOINED);
    assertThat(closed.leftAt()).isEqualTo(LEFT);
  }
}
