package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("application.recording")
public record RecordingProperties(
    @NotNull URI url,
    @NotBlank String apiKey,
    @NotBlank String apiSecret,
    @NotBlank String layout,
    String s3Endpoint,
    String s3Region,
    String s3Bucket,
    String s3AccessKey,
    String s3SecretKey,
    String publicBaseUrl) {

  public boolean storageConfigured() {
    return hasText(s3Bucket) && hasText(s3AccessKey) && hasText(s3SecretKey);
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
  }
}
