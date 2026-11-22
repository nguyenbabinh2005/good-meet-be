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
  public String containerPath(String location) {
    return join(properties.containerDirectory(), location);
  }

  @Override
  public String hostPath(String location) {
    return join(properties.hostDirectory(), location);
  }

  private static String join(String directory, String location) {
    String base = directory.endsWith("/") ? directory.substring(0, directory.length() - 1) : directory;
    return base + "/" + location;
  }
}
