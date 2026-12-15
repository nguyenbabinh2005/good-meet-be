package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

class ConfiguredRecordingStorageTest {

  private static ConfiguredRecordingStorage storage(String publicBaseUrl) {
    return new ConfiguredRecordingStorage(
        new RecordingProperties(
            URI.create("wss://demo.livekit.cloud"),
            "key",
            "secret",
            "grid",
            "https://account.r2.cloudflarestorage.com",
            "auto",
            "recordings",
            "access",
            "secret-key",
            publicBaseUrl));
  }

  @Test
  void publicUrlJoinsBaseUrlAndLocation() {
    assertThat(storage("https://pub-abc.r2.dev").publicUrl("gm-abcd-efgh/file.mp4"))
        .isEqualTo("https://pub-abc.r2.dev/gm-abcd-efgh/file.mp4");
  }

  @Test
  void publicUrlDoesNotDuplicateTrailingSlash() {
    assertThat(storage("https://pub-abc.r2.dev/").publicUrl("gm-abcd-efgh/file.mp4"))
        .isEqualTo("https://pub-abc.r2.dev/gm-abcd-efgh/file.mp4");
  }

  @Test
  void publicUrlIgnoresSurroundingWhitespaceOfBaseUrl() {
    assertThat(storage("  https://files.example.com/recordings/ ").publicUrl("a/b.mp4"))
        .isEqualTo("https://files.example.com/recordings/a/b.mp4");
  }

  @Test
  void publicUrlIsNullWhenBaseUrlIsNotConfigured() {
    assertThat(storage(null).publicUrl("gm-abcd-efgh/file.mp4")).isNull();
  }

  @Test
  void publicUrlIsNullWhenBaseUrlIsBlank() {
    assertThat(storage("   ").publicUrl("gm-abcd-efgh/file.mp4")).isNull();
  }
}
