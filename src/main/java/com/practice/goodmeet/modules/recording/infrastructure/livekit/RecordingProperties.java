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
    @NotBlank String containerDirectory,
    @NotBlank String hostDirectory) {}
