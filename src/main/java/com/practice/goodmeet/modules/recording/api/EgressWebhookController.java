package com.practice.goodmeet.modules.recording.api;

import com.practice.goodmeet.modules.recording.application.EgressGateway;
import com.practice.goodmeet.modules.recording.application.RecordingService;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class EgressWebhookController {

  private final EgressGateway egressGateway;
  private final RecordingService recordingService;

  EgressWebhookController(EgressGateway egressGateway, RecordingService recordingService) {
    this.egressGateway = egressGateway;
    this.recordingService = recordingService;
  }

  @PostMapping("/livekit/egress-webhooks")
  void receive(
      HttpServletRequest request,
      @RequestHeader(name = "Authorization", required = false) String authorization)
      throws IOException {
    String body = new String(request.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    egressGateway
        .decodeWebhook(body, authorization)
        .ifPresent(ended -> recordingService.onEgressEnded(ended.egressId(), ended.completed()));
  }
}
