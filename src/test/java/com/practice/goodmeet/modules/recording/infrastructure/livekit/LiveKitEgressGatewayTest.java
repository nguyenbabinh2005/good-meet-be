package com.practice.goodmeet.modules.recording.infrastructure.livekit;

import static com.practice.goodmeet.testsupport.HttpAssertions.assertStatus;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import livekit.LivekitEgress;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class LiveKitEgressGatewayTest {

  private static RecordingProperties properties(
      String endpoint, String region, String bucket, String accessKey, String secretKey) {
    return new RecordingProperties(
        URI.create("wss://demo.livekit.cloud"),
        "key",
        "secret",
        "grid",
        endpoint,
        region,
        bucket,
        accessKey,
        secretKey,
        "https://pub-abc.r2.dev");
  }

  private static RecordingProperties r2() {
    return properties(
        "https://account.r2.cloudflarestorage.com", "auto", "recordings", "access", "secret-key");
  }

  @Test
  void fileOutputRecordsMp4WithGivenObjectKey() {
    LivekitEgress.EncodedFileOutput output =
        LiveKitEgressGateway.fileOutput(r2(), "gm-abcd-efgh/file.mp4");

    assertThat(output.getFileType()).isEqualTo(LivekitEgress.EncodedFileType.MP4);
    assertThat(output.getFilepath()).isEqualTo("gm-abcd-efgh/file.mp4");
  }

  @Test
  void fileOutputUploadsToConfiguredBucketWithCredentials() {
    LivekitEgress.EncodedFileOutput output = LiveKitEgressGateway.fileOutput(r2(), "a/b.mp4");

    assertThat(output.hasS3()).isTrue();
    assertThat(output.getS3().getBucket()).isEqualTo("recordings");
    assertThat(output.getS3().getAccessKey()).isEqualTo("access");
    assertThat(output.getS3().getSecret()).isEqualTo("secret-key");
  }

  @Test
  void fileOutputUsesPathStyleForCustomEndpointSuchAsR2() {
    LivekitEgress.S3Upload s3 = LiveKitEgressGateway.fileOutput(r2(), "a/b.mp4").getS3();

    assertThat(s3.getEndpoint()).isEqualTo("https://account.r2.cloudflarestorage.com");
    assertThat(s3.getForcePathStyle()).isTrue();
    assertThat(s3.getRegion()).isEqualTo("auto");
  }

  @Test
  void fileOutputLeavesEndpointEmptyAndVirtualHostStyleForAws() {
    LivekitEgress.S3Upload s3 =
        LiveKitEgressGateway.fileOutput(
                properties(null, "ap-southeast-1", "recordings", "access", "secret-key"), "a/b.mp4")
            .getS3();

    assertThat(s3.getEndpoint()).isEmpty();
    assertThat(s3.getForcePathStyle()).isFalse();
    assertThat(s3.getRegion()).isEqualTo("ap-southeast-1");
  }

  @Test
  void fileOutputOmitsRegionWhenNotConfigured() {
    LivekitEgress.S3Upload s3 =
        LiveKitEgressGateway.fileOutput(
                properties("https://account.r2.cloudflarestorage.com", " ", "recordings", "access", "secret-key"),
                "a/b.mp4")
            .getS3();

    assertThat(s3.getRegion()).isEmpty();
  }

  @Test
  void fileOutputFailsWith503WhenBucketIsMissing() {
    assertStatus(
        () ->
            LiveKitEgressGateway.fileOutput(
                properties("https://x.r2.cloudflarestorage.com", "auto", "", "access", "secret-key"),
                "a/b.mp4"),
        HttpStatus.SERVICE_UNAVAILABLE);
  }

  @Test
  void fileOutputFailsWith503WhenCredentialsAreMissing() {
    assertStatus(
        () ->
            LiveKitEgressGateway.fileOutput(
                properties("https://x.r2.cloudflarestorage.com", "auto", "recordings", null, "secret-key"),
                "a/b.mp4"),
        HttpStatus.SERVICE_UNAVAILABLE);
    assertStatus(
        () ->
            LiveKitEgressGateway.fileOutput(
                properties("https://x.r2.cloudflarestorage.com", "auto", "recordings", "access", null),
                "a/b.mp4"),
        HttpStatus.SERVICE_UNAVAILABLE);
  }
}
