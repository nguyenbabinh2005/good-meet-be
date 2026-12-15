package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import com.practice.goodmeet.modules.recording.application.RecordingStorage;
import org.springframework.stereotype.Component;

@Component
class ConfiguredRecordingStorage implements RecordingStorage {

  private final RecordingProperties properties;

  ConfiguredRecordingStorage(RecordingProperties properties) {
    this.properties = properties;
  }

  @Override
  public String publicUrl(String location) {
    String base = properties.publicBaseUrl();
    if (base == null || base.isBlank()) {
      return null;
    }
    String trimmed = base.strip();
    String normalized = trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    return normalized + "/" + location;
  }
}
