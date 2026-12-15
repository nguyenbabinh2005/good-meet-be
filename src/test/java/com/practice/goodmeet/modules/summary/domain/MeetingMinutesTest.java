package com.practice.goodmeet.modules.summary.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class MeetingMinutesTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private final UUID meetingId = UUID.randomUUID();
  private final UUID sessionId = UUID.randomUUID();

  private MeetingMinutes started() {
    return MeetingMinutes.start(meetingId, sessionId, NOW);
  }

  @Test
  void startCreatesGeneratingMinutesWithoutContent() {
    MeetingMinutes minutes = started();

    assertThat(minutes.id()).isNotNull();
    assertThat(minutes.meetingId()).isEqualTo(meetingId);
    assertThat(minutes.sessionId()).isEqualTo(sessionId);
    assertThat(minutes.status()).isEqualTo(MinutesStatus.GENERATING);
    assertThat(minutes.summaryText()).isNull();
    assertThat(minutes.content()).isNull();
    assertThat(minutes.errorMessage()).isNull();
    assertThat(minutes.createdAt()).isEqualTo(NOW);
  }

  @Test
  void completeStoresSummaryAndContent() {
    MinutesContent content =
        new MinutesContent(
            List.of("Ý 1"),
            List.of("Quyết định 1"),
            List.of(new ActionItem("An", "Viết báo cáo", "2026-02-01")));

    MeetingMinutes completed = started().complete("Tóm tắt", content);

    assertThat(completed.status()).isEqualTo(MinutesStatus.COMPLETED);
    assertThat(completed.summaryText()).isEqualTo("Tóm tắt");
    assertThat(completed.content()).isEqualTo(content);
    assertThat(completed.errorMessage()).isNull();
  }

  @Test
  void completeKeepsIdentityFields() {
    MeetingMinutes minutes = started();

    MeetingMinutes completed =
        minutes.complete("Tóm tắt", new MinutesContent(List.of(), List.of(), List.of()));

    assertThat(completed.id()).isEqualTo(minutes.id());
    assertThat(completed.meetingId()).isEqualTo(meetingId);
    assertThat(completed.sessionId()).isEqualTo(sessionId);
    assertThat(completed.createdAt()).isEqualTo(NOW);
  }

  @Test
  void failStoresMessageAndClearsContent() {
    MeetingMinutes failed = started().fail("Gemini request failed");

    assertThat(failed.status()).isEqualTo(MinutesStatus.FAILED);
    assertThat(failed.errorMessage()).isEqualTo("Gemini request failed");
    assertThat(failed.summaryText()).isNull();
    assertThat(failed.content()).isNull();
  }

  @Test
  void failWithNullMessageUsesDefaultMessage() {
    MeetingMinutes failed = started().fail(null);

    assertThat(failed.errorMessage()).isEqualTo("Unknown error");
  }

  @Test
  void failTruncatesMessageLongerThanLimit() {
    MeetingMinutes failed = started().fail("x".repeat(5000));

    assertThat(failed.errorMessage()).hasSize(1000);
  }

  @Test
  void failKeepsMessageExactlyAtLimit() {
    String message = "y".repeat(1000);

    MeetingMinutes failed = started().fail(message);

    assertThat(failed.errorMessage()).isEqualTo(message);
  }

  @Test
  void failKeepsIdentityFields() {
    MeetingMinutes minutes = started();

    MeetingMinutes failed = minutes.fail("boom");

    assertThat(failed.id()).isEqualTo(minutes.id());
    assertThat(failed.meetingId()).isEqualTo(meetingId);
    assertThat(failed.sessionId()).isEqualTo(sessionId);
    assertThat(failed.createdAt()).isEqualTo(NOW);
  }
}
