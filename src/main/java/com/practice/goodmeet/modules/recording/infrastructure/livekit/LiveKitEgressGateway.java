package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import com.practice.goodmeet.modules.recording.application.EgressGateway;
import io.livekit.server.EgressServiceClient;
import io.livekit.server.WebhookReceiver;
import java.io.IOException;
import java.net.URI;
import java.util.Optional;
import livekit.LivekitEgress;
import livekit.LivekitWebhook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import retrofit2.Call;
import retrofit2.Response;

@Component
class LiveKitEgressGateway implements EgressGateway {

  private final RecordingProperties properties;
  private final EgressServiceClient egressServiceClient;
  private final WebhookReceiver webhookReceiver;

  LiveKitEgressGateway(RecordingProperties properties) {
    this.properties = properties;
    this.egressServiceClient =
        EgressServiceClient.createClient(
            toHttpUrl(properties.url()), properties.apiKey(), properties.apiSecret());
    this.webhookReceiver = new WebhookReceiver(properties.apiKey(), properties.apiSecret());
  }

  @Override
  public String startRoomComposite(String roomName, String filepath) {
    LivekitEgress.EncodedFileOutput output =
        LivekitEgress.EncodedFileOutput.newBuilder()
            .setFileType(LivekitEgress.EncodedFileType.MP4)
            .setFilepath(filepath)
            .build();
    Response<LivekitEgress.EgressInfo> response =
        execute(
            egressServiceClient.startRoomCompositeEgress(roomName, output, properties.layout()));
    if (!response.isSuccessful()) {
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY,
          "LiveKit StartRoomCompositeEgress failed with HTTP " + response.code());
    }
    return response.body().getEgressId();
  }

  @Override
  public void stop(String egressId) {
    execute(egressServiceClient.stopEgress(egressId));
  }

  @Override
  public Optional<EgressEnded> decodeWebhook(String body, String authorization) {
    LivekitWebhook.WebhookEvent event;
    try {
      event = webhookReceiver.receive(body, authorization);
    } catch (Exception exception) {
      throw new ResponseStatusException(
          HttpStatus.UNAUTHORIZED, "LiveKit webhook verification failed");
    }
    if (!"egress_ended".equals(event.getEvent()) || !event.hasEgressInfo()) {
      return Optional.empty();
    }
    LivekitEgress.EgressInfo info = event.getEgressInfo();
    return Optional.of(
        new EgressEnded(
            info.getEgressId(), info.getStatus() == LivekitEgress.EgressStatus.EGRESS_COMPLETE));
  }

  private static <T> Response<T> execute(Call<T> call) {
    try {
      return call.execute();
    } catch (IOException exception) {
      throw new ResponseStatusException(
          HttpStatus.BAD_GATEWAY, "Could not reach the LiveKit server");
    }
  }

  private static String toHttpUrl(URI url) {
    String value = url.toString();
    if (value.startsWith("wss:")) {
      return "https:" + value.substring(4);
    }
    if (value.startsWith("ws:")) {
      return "http:" + value.substring(3);
    }
    return value;
  }
}
