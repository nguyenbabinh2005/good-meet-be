package com.practice.goodmeet.modules.chat.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ChatMessageTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  @Test
  void createStripsContent() {
    ChatMessage message =
        ChatMessage.create(
            UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "  xin chào \n", NOW);

    assertThat(message.content()).isEqualTo("xin chào");
  }

  @Test
  void createKeepsGivenFields() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    UUID senderId = UUID.randomUUID();

    ChatMessage message = ChatMessage.create(meetingId, sessionId, senderId, "hi", NOW);

    assertThat(message.id()).isNotNull();
    assertThat(message.meetingId()).isEqualTo(meetingId);
    assertThat(message.sessionId()).isEqualTo(sessionId);
    assertThat(message.senderParticipantId()).isEqualTo(senderId);
    assertThat(message.sentAt()).isEqualTo(NOW);
  }

  @Test
  void createGeneratesDistinctIds() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    UUID senderId = UUID.randomUUID();

    ChatMessage first = ChatMessage.create(meetingId, sessionId, senderId, "hi", NOW);
    ChatMessage second = ChatMessage.create(meetingId, sessionId, senderId, "hi", NOW);

    assertThat(first.id()).isNotEqualTo(second.id());
  }
}
