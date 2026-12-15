package com.practice.goodmeet.modules.participant.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.practice.goodmeet.modules.participant.contract.ParticipantRole;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ParticipantTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void registeredUserGetsUserPrefixedMediaIdentity() {
    Participant participant =
        Participant.create(
            UUID.randomUUID(), UUID.randomUUID(), "An", ParticipantRole.PARTICIPANT, NOW);

    assertThat(participant.mediaIdentity()).isEqualTo("user_" + participant.id());
  }

  @Test
  void anonymousGuestGetsGuestPrefixedMediaIdentity() {
    Participant participant =
        Participant.create(UUID.randomUUID(), null, "Khách", ParticipantRole.GUEST, NOW);

    assertThat(participant.mediaIdentity()).isEqualTo("guest_" + participant.id());
  }

  @Test
  void createStripsDisplayName() {
    Participant participant =
        Participant.create(UUID.randomUUID(), null, "  Khách  ", ParticipantRole.GUEST, NOW);

    assertThat(participant.displayName()).isEqualTo("Khách");
  }

  @Test
  void createKeepsGivenFields() {
    UUID meetingId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();

    Participant participant =
        Participant.create(meetingId, userId, "An", ParticipantRole.HOST, NOW);

    assertThat(participant.meetingId()).isEqualTo(meetingId);
    assertThat(participant.userId()).isEqualTo(userId);
    assertThat(participant.role()).isEqualTo(ParticipantRole.HOST);
    assertThat(participant.createdAt()).isEqualTo(NOW);
    assertThat(participant.id()).isNotNull();
  }

  @Test
  void createGeneratesDistinctIdsAndIdentities() {
    UUID meetingId = UUID.randomUUID();

    Participant first = Participant.create(meetingId, null, "A", ParticipantRole.GUEST, NOW);
    Participant second = Participant.create(meetingId, null, "A", ParticipantRole.GUEST, NOW);

    assertThat(first.id()).isNotEqualTo(second.id());
    assertThat(first.mediaIdentity()).isNotEqualTo(second.mediaIdentity());
  }
}
