package com.practice.goodmeet.modules.meeting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InvitationTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void ofNormalizesEmail() {
    UUID meetingId = UUID.randomUUID();

    Invitation invitation = Invitation.of(meetingId, "  Guest@Example.COM ", NOW);

    assertThat(invitation.email()).isEqualTo("guest@example.com");
    assertThat(invitation.meetingId()).isEqualTo(meetingId);
    assertThat(invitation.createdAt()).isEqualTo(NOW);
    assertThat(invitation.id()).isNotNull();
  }

  @Test
  void normalizeEmailStripsAndLowercases() {
    assertThat(Invitation.normalizeEmail(" A@B.Com ")).isEqualTo("a@b.com");
  }
}
