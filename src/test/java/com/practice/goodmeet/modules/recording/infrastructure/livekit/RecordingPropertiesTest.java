package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import org.junit.jupiter.api.Test;

class RecordingPropertiesTest {

  private static RecordingProperties properties(String bucket, String accessKey, String secretKey) {
    return new RecordingProperties(
        URI.create("wss://demo.livekit.cloud"),
        "key",
        "secret",
        "grid",
        "https://account.r2.cloudflarestorage.com",
        "auto",
        bucket,
        accessKey,
        secretKey,
        "https://pub-abc.r2.dev");
  }

  @Test
  void storageIsConfiguredWhenBucketAndCredentialsArePresent() {
    assertThat(properties("recordings", "access", "secret-key").storageConfigured()).isTrue();
  }

  @Test
  void storageIsNotConfiguredWithoutBucket() {
    assertThat(properties(null, "access", "secret-key").storageConfigured()).isFalse();
    assertThat(properties("  ", "access", "secret-key").storageConfigured()).isFalse();
  }

  @Test
  void storageIsNotConfiguredWithoutAccessKey() {
    assertThat(properties("recordings", null, "secret-key").storageConfigured()).isFalse();
    assertThat(properties("recordings", "", "secret-key").storageConfigured()).isFalse();
  }

  @Test
  void storageIsNotConfiguredWithoutSecretKey() {
    assertThat(properties("recordings", "access", null).storageConfigured()).isFalse();
    assertThat(properties("recordings", "access", " ").storageConfigured()).isFalse();
  }

  @Test
  void storageIsNotConfiguredWhenNothingIsSet() {
    assertThat(properties(null, null, null).storageConfigured()).isFalse();
  }

  @Test
  void endpointRegionAndPublicUrlAreOptionalForStorage() {
    RecordingProperties properties =
        new RecordingProperties(
            URI.create("wss://demo.livekit.cloud"),
            "key",
            "secret",
            "grid",
            null,
            null,
            "recordings",
            "access",
            "secret-key",
            null);

    assertThat(properties.storageConfigured()).isTrue();
  }
}
