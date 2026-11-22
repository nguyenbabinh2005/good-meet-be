package com.practice.goodmeet.modules.summary.infrastructure.gemini;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("application.gemini")
public record GeminiProperties(String apiKey, String model, String baseUrl, Duration timeout) {}
