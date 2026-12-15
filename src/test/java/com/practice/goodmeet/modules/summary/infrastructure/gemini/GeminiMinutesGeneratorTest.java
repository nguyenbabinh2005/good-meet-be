package com.practice.goodmeet.modules.summary.infrastructure.gemini;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.practice.goodmeet.modules.summary.application.MinutesGenerationException;
import com.practice.goodmeet.modules.summary.application.MinutesGenerator;
import com.practice.goodmeet.modules.summary.domain.ActionItem;
import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class GeminiMinutesGeneratorTest {

  private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");

  private static final String VALID_MINUTES =
      """
      {
        "summary_text": "Tóm tắt",
        "discussion_points": ["Ý 1", "Ý 2"],
        "decisions": ["Quyết định 1"],
        "action_items": [
          {"assignee": "An", "task": "Viết báo cáo", "deadline": "2026-02-01"},
          {"assignee": "Bình", "task": "Review", "deadline": null},
          {"assignee": "Chi", "task": "Kiểm thử"}
        ]
      }
      """;

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final AtomicInteger calls = new AtomicInteger();
  private final AtomicReference<String> requestPath = new AtomicReference<>();
  private final AtomicReference<String> requestMethod = new AtomicReference<>();
  private final AtomicReference<String> requestApiKey = new AtomicReference<>();
  private final AtomicReference<String> requestContentType = new AtomicReference<>();
  private final AtomicReference<String> requestBody = new AtomicReference<>();
  private volatile int responseStatus = 200;
  private volatile String responseBody = "{}";
  private HttpServer server;

  private final List<TranscriptLine> lines =
      List.of(
          new TranscriptLine(UUID.randomUUID(), "An", "Xin chào", "vi", NOW),
          new TranscriptLine(UUID.randomUUID(), "Bình", "Chào An", "vi", NOW.plusSeconds(2)));

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(
        "/",
        exchange -> {
          calls.incrementAndGet();
          requestPath.set(exchange.getRequestURI().getPath());
          requestMethod.set(exchange.getRequestMethod());
          requestApiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
          requestContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
          requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().add("Content-Type", "application/json");
          exchange.sendResponseHeaders(responseStatus, bytes.length);
          try (OutputStream out = exchange.getResponseBody()) {
            out.write(bytes);
          }
        });
    server.start();
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private String baseUrl() {
    return "http://127.0.0.1:" + server.getAddress().getPort();
  }

  private GeminiMinutesGenerator generator(String apiKey, String baseUrl) {
    return new GeminiMinutesGenerator(
        new GeminiProperties(apiKey, "gemini-test", baseUrl, Duration.ofSeconds(5)),
        objectMapper,
        RestClient.builder());
  }

  private GeminiMinutesGenerator generator() {
    return generator("secret-key", baseUrl());
  }

  private String candidate(String text) throws JsonProcessingException {
    return objectMapper.writeValueAsString(
        Map.of(
            "candidates",
            List.of(Map.of("content", Map.of("parts", List.of(Map.of("text", text)))))));
  }

  private JsonNode sentBody() throws JsonProcessingException {
    return objectMapper.readTree(requestBody.get());
  }

  @Test
  void generateFailsWithoutCallingGeminiWhenApiKeyIsNull() {
    assertThatThrownBy(() -> generator(null, baseUrl()).generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessage("Gemini API key is not configured");

    assertThat(calls.get()).isZero();
  }

  @Test
  void generateFailsWithoutCallingGeminiWhenApiKeyIsBlank() {
    assertThatThrownBy(() -> generator("   ", baseUrl()).generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessage("Gemini API key is not configured");

    assertThat(calls.get()).isZero();
  }

  @Test
  void generatePostsToGenerateContentEndpointOfConfiguredModel() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    generator().generate("Họp", lines);

    assertThat(calls.get()).isEqualTo(1);
    assertThat(requestMethod.get()).isEqualTo("POST");
    assertThat(requestPath.get()).isEqualTo("/v1beta/models/gemini-test:generateContent");
    assertThat(requestApiKey.get()).isEqualTo("secret-key");
    assertThat(requestContentType.get()).startsWith("application/json");
  }

  @Test
  void generateSendsTitleAndTranscriptAsUserPrompt() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    generator().generate("Họp tuần", lines);

    JsonNode content = sentBody().path("contents").path(0);
    assertThat(content.path("role").asText()).isEqualTo("user");
    assertThat(content.path("parts").path(0).path("text").asText())
        .isEqualTo("Tiêu đề cuộc họp: Họp tuần\n\nLời thoại:\nAn: Xin chào\nBình: Chào An");
  }

  @Test
  void generateSendsSystemInstruction() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    generator().generate("Họp", lines);

    assertThat(sentBody().path("systemInstruction").path("parts").path(0).path("text").asText())
        .contains("thư ký cuộc họp")
        .contains("không bịa thêm");
  }

  @Test
  void generateRequestsStructuredJsonWithLowTemperature() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    generator().generate("Họp", lines);

    JsonNode config = sentBody().path("generationConfig");
    assertThat(config.path("responseMimeType").asText()).isEqualTo("application/json");
    assertThat(config.path("temperature").asDouble()).isEqualTo(0.2);
  }

  @Test
  void generateSendsResponseSchemaWithRequiredFields() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    generator().generate("Họp", lines);

    JsonNode schema = sentBody().path("generationConfig").path("responseSchema");
    assertThat(schema.path("type").asText()).isEqualTo("OBJECT");
    assertThat(schema.path("required"))
        .extracting(JsonNode::asText)
        .containsExactly("summary_text", "discussion_points", "decisions", "action_items");
    JsonNode properties = schema.path("properties");
    assertThat(properties.has("summary_text")).isTrue();
    assertThat(properties.path("discussion_points").path("type").asText()).isEqualTo("ARRAY");
    assertThat(properties.path("decisions").path("type").asText()).isEqualTo("ARRAY");
    JsonNode actionItem = properties.path("action_items").path("items");
    assertThat(actionItem.path("required"))
        .extracting(JsonNode::asText)
        .containsExactly("assignee", "task");
    assertThat(actionItem.path("properties").path("deadline").path("nullable").asBoolean()).isTrue();
  }

  @Test
  void generateParsesSummaryAndLists() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    MinutesGenerator.GeneratedMinutes minutes = generator().generate("Họp", lines);

    assertThat(minutes.summaryText()).isEqualTo("Tóm tắt");
    assertThat(minutes.content().discussionPoints()).containsExactly("Ý 1", "Ý 2");
    assertThat(minutes.content().decisions()).containsExactly("Quyết định 1");
  }

  @Test
  void generateParsesActionItemsWithOptionalDeadline() throws Exception {
    responseBody = candidate(VALID_MINUTES);

    MinutesGenerator.GeneratedMinutes minutes = generator().generate("Họp", lines);

    assertThat(minutes.content().actionItems())
        .extracting(ActionItem::assignee, ActionItem::task, ActionItem::deadline)
        .containsExactly(
            tuple("An", "Viết báo cáo", "2026-02-01"),
            tuple("Bình", "Review", null),
            tuple("Chi", "Kiểm thử", null));
  }

  @Test
  void generateUsesEmptyDefaultsWhenFieldsAreMissing() throws Exception {
    responseBody = candidate("{}");

    MinutesGenerator.GeneratedMinutes minutes = generator().generate("Họp", lines);

    assertThat(minutes.summaryText()).isEmpty();
    assertThat(minutes.content().discussionPoints()).isEmpty();
    assertThat(minutes.content().decisions()).isEmpty();
    assertThat(minutes.content().actionItems()).isEmpty();
  }

  @Test
  void generateFailsWhenThereAreNoCandidates() {
    responseBody = "{\"candidates\":[]}";

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessage("Gemini returned an empty response");
  }

  @Test
  void generateFailsWhenResponseTextIsBlank() throws Exception {
    responseBody = candidate("   ");

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessage("Gemini returned an empty response");
  }

  @Test
  void generateWrapsServerErrors() {
    responseStatus = 500;
    responseBody = "{\"error\":\"boom\"}";

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessageStartingWith("Gemini request failed: ")
        .hasCauseInstanceOf(RestClientException.class);
  }

  @Test
  void generateWrapsClientErrors() {
    responseStatus = 400;
    responseBody = "{\"error\":\"bad request\"}";

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessageStartingWith("Gemini request failed: ")
        .hasCauseInstanceOf(RestClientException.class);
  }

  @Test
  void generateWrapsMalformedResponseEnvelope() {
    responseBody = "not json";

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessageStartingWith("Gemini request failed: ")
        .hasCauseInstanceOf(JsonProcessingException.class);
  }

  @Test
  void generateWrapsMalformedMinutesJson() throws Exception {
    responseBody = candidate("not json");

    assertThatThrownBy(() -> generator().generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessageStartingWith("Gemini request failed: ")
        .hasCauseInstanceOf(JsonProcessingException.class);
  }

  @Test
  void generateWrapsConnectionFailure() throws IOException {
    int closedPort;
    try (ServerSocket socket = new ServerSocket(0)) {
      closedPort = socket.getLocalPort();
    }
    GeminiMinutesGenerator unreachable = generator("secret-key", "http://127.0.0.1:" + closedPort);

    assertThatThrownBy(() -> unreachable.generate("Họp", lines))
        .isInstanceOf(MinutesGenerationException.class)
        .hasMessageStartingWith("Gemini request failed: ")
        .hasCauseInstanceOf(RestClientException.class);
  }
}
