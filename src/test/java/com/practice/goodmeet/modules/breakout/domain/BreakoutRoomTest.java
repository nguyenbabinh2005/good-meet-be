package com.practice.goodmeet.modules.breakout.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BreakoutRoomTest {

  private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant CLOSED = Instant.parse("2026-01-01T00:10:00Z");

  @Test
  void createStartsOpenWithStrippedName() {
    BreakoutRoom room = BreakoutRoom.create(UUID.randomUUID(), UUID.randomUUID(), "  Nhóm 1 ", CREATED);

    assertThat(room.name()).isEqualTo("Nhóm 1");
    assertThat(room.isOpen()).isTrue();
    assertThat(room.closedAt()).isNull();
    assertThat(room.createdAt()).isEqualTo(CREATED);
  }

  @Test
  void createDerivesMediaRoomIdFromId() {
    BreakoutRoom room = BreakoutRoom.create(UUID.randomUUID(), UUID.randomUUID(), "Nhóm", CREATED);

    assertThat(room.mediaRoomId()).isEqualTo("breakout-" + room.id());
  }

  @Test
  void createKeepsMeetingAndSession() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();

    BreakoutRoom room = BreakoutRoom.create(meetingId, sessionId, "Nhóm", CREATED);

    assertThat(room.meetingId()).isEqualTo(meetingId);
    assertThat(room.sessionId()).isEqualTo(sessionId);
  }

  @Test
  void closedSetsCloseTimeAndKeepsOtherFields() {
    BreakoutRoom room = BreakoutRoom.create(UUID.randomUUID(), UUID.randomUUID(), "Nhóm", CREATED);

    BreakoutRoom closed = room.closed(CLOSED);

    assertThat(closed.isOpen()).isFalse();
    assertThat(closed.closedAt()).isEqualTo(CLOSED);
    assertThat(closed.id()).isEqualTo(room.id());
    assertThat(closed.name()).isEqualTo(room.name());
    assertThat(closed.mediaRoomId()).isEqualTo(room.mediaRoomId());
    assertThat(closed.createdAt()).isEqualTo(CREATED);
  }
}
