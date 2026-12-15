package com.practice.goodmeet.modules.recording.application;

import java.util.Optional;

public interface EgressGateway {

  String startRoomComposite(String roomName, String objectKey);

  void stop(String egressId);

  Optional<EgressEnded> decodeWebhook(String body, String authorization);

  record EgressEnded(String egressId, boolean completed) {}
}
