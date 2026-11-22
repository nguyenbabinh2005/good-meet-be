package com.practice.goodmeet.modules.recording.application;

public interface RecordingStorage {

  String containerPath(String location);

  String hostPath(String location);
}
