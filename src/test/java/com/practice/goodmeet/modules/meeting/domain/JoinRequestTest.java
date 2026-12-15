package com.practice.goodmeet.modules.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class JoinRequestTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void ofKeepsGivenValues() {
    UUID meetingId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();

    JoinRequest request = JoinRequest.of(meetingId, userId, "An", NOW);

    assertThat(request.id()).isNotNull();
    assertThat(request.meetingId()).isEqualTo(meetingId);
    assertThat(request.userId()).isEqualTo(userId);
    assertThat(request.displayName()).isEqualTo("An");
    assertThat(request.requestedAt()).isEqualTo(NOW);
  }

  @Test
  void ofAllowsAnonymousGuest() {
    JoinRequest request = JoinRequest.of(UUID.randomUUID(), null, "Khách", NOW);

    assertThat(request.userId()).isNull();
  }

  @Test
  void ofGeneratesDistinctIds() {
    UUID meetingId = UUID.randomUUID();

    JoinRequest first = JoinRequest.of(meetingId, null, "A", NOW);
    JoinRequest second = JoinRequest.of(meetingId, null, "A", NOW);

    assertThat(first.id()).isNotEqualTo(second.id());
  }
}
