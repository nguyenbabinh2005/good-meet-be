package com.practice.goodmeet.modules.transcript.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PendingUtteranceTest {

  private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant T1 = T0.plusSeconds(1);
  private static final Instant T2 = T0.plusSeconds(2);

  private PendingUtterance start(String text, String language) {
    return PendingUtterance.start(
        UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "An", language, text, T0);
  }

  @Test
  void startCreatesSinglePartWithSameFirstAndLastTime() {
    UUID meetingId = UUID.randomUUID();
    UUID sessionId = UUID.randomUUID();
    UUID participantId = UUID.randomUUID();

    PendingUtterance utterance =
        PendingUtterance.start(meetingId, sessionId, participantId, "An", "vi", "Xin chào", T0);

    assertThat(utterance.meetingId()).isEqualTo(meetingId);
    assertThat(utterance.sessionId()).isEqualTo(sessionId);
    assertThat(utterance.participantId()).isEqualTo(participantId);
    assertThat(utterance.speakerName()).isEqualTo("An");
    assertThat(utterance.language()).isEqualTo("vi");
    assertThat(utterance.parts()).containsExactly("Xin chào");
    assertThat(utterance.firstSpokenAt()).isEqualTo(T0);
    assertThat(utterance.lastReceivedAt()).isEqualTo(T0);
  }

  @Test
  void appendAddsNewPartAndUpdatesLastReceivedAt() {
    PendingUtterance merged = start("Xin chào", "vi").append("các bạn", "vi", T1);

    assertThat(merged.parts()).containsExactly("Xin chào", "các bạn");
    assertThat(merged.firstSpokenAt()).isEqualTo(T0);
    assertThat(merged.lastReceivedAt()).isEqualTo(T1);
  }

  @Test
  void appendSkipsConsecutiveDuplicateIgnoringCase() {
    PendingUtterance merged = start("Xin chào", "vi").append("xin CHÀO", "vi", T1);

    assertThat(merged.parts()).containsExactly("Xin chào");
    assertThat(merged.lastReceivedAt()).isEqualTo(T1);
  }

  @Test
  void appendKeepsNonConsecutiveDuplicate() {
    PendingUtterance merged =
        start("a", "vi").append("b", "vi", T1).append("a", "vi", T2);

    assertThat(merged.parts()).containsExactly("a", "b", "a");
  }

  @Test
  void appendKeepsOldLanguageWhenNewLanguageIsNull() {
    PendingUtterance merged = start("a", "vi").append("b", null, T1);

    assertThat(merged.language()).isEqualTo("vi");
  }

  @Test
  void appendReplacesLanguageWhenNewLanguageIsProvided() {
    PendingUtterance merged = start("a", "vi").append("b", "en", T1);

    assertThat(merged.language()).isEqualTo("en");
  }

  @Test
  void appendUsesNewLanguageWhenOldLanguageIsNull() {
    PendingUtterance merged = start("a", null).append("b", "en", T1);

    assertThat(merged.language()).isEqualTo("en");
  }

  @Test
  void appendDoesNotMutateOriginal() {
    PendingUtterance original = start("a", "vi");

    original.append("b", "vi", T1);

    assertThat(original.parts()).containsExactly("a");
    assertThat(original.lastReceivedAt()).isEqualTo(T0);
  }

  @Test
  void appendProducesImmutableParts() {
    PendingUtterance merged = start("a", "vi").append("b", "vi", T1);

    assertThatThrownBy(() -> merged.parts().add("c"))
        .isInstanceOf(UnsupportedOperationException.class);
  }

  @Test
  void contentJoinsPartsWithSpace() {
    PendingUtterance merged =
        start("Xin", "vi").append("chào", "vi", T1).append("các bạn", "vi", T2);

    assertThat(merged.content()).isEqualTo("Xin chào các bạn");
  }

  @Test
  void contentOfSinglePartIsThatPart() {
    assertThat(start("Xin chào", "vi").content()).isEqualTo("Xin chào");
  }
}
