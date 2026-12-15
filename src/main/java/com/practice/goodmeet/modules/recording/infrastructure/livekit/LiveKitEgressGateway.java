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
  public String startRoomComposite(String roomName, String objectKey) {
    LivekitEgress.EncodedFileOutput output = fileOutput(properties, objectKey);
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

  static LivekitEgress.EncodedFileOutput fileOutput(RecordingProperties properties, String objectKey) {
    if (!properties.storageConfigured()) {
      throw new ResponseStatusException(
          HttpStatus.SERVICE_UNAVAILABLE, "Recording storage is not configured");
    }
    LivekitEgress.S3Upload.Builder s3 =
        LivekitEgress.S3Upload.newBuilder()
            .setBucket(properties.s3Bucket())
            .setAccessKey(properties.s3AccessKey())
            .setSecret(properties.s3SecretKey());
    if (hasText(properties.s3Endpoint())) {
      s3.setEndpoint(properties.s3Endpoint()).setForcePathStyle(true);
    }
    if (hasText(properties.s3Region())) {
      s3.setRegion(properties.s3Region());
    }
    return LivekitEgress.EncodedFileOutput.newBuilder()
        .setFileType(LivekitEgress.EncodedFileType.MP4)
        .setFilepath(objectKey)
        .setS3(s3.build())
        .build();
  }

  private static boolean hasText(String value) {
    return value != null && !value.isBlank();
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
