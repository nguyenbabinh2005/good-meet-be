package com.practice.goodmeet.modules.summary.infrastructure.gemini;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.practice.goodmeet.modules.summary.application.MinutesGenerationException;
import com.practice.goodmeet.modules.summary.application.MinutesGenerator;
import com.practice.goodmeet.modules.summary.domain.ActionItem;
import com.practice.goodmeet.modules.summary.domain.MinutesContent;
import com.practice.goodmeet.modules.transcript.contract.TranscriptLine;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
class GeminiMinutesGenerator implements MinutesGenerator {

  private static final String SYSTEM_PROMPT =
      """
      Bạn là thư ký cuộc họp. Bạn nhận lời thoại của một cuộc họp, mỗi dòng có dạng "Tên người nói: nội dung".
      Hãy lập biên bản bằng đúng ngôn ngữ chính của lời thoại.
      Chỉ dùng thông tin có trong lời thoại, không bịa thêm.
      summary_text là đoạn tóm tắt ngắn từ 2 đến 4 câu.
      discussion_points là các nội dung trao đổi chính.
      decisions là các quyết định đã được thống nhất, để mảng rỗng nếu không có.
      action_items là các việc cần làm, mỗi việc gồm người phụ trách (assignee), nội dung (task) và hạn (deadline), để deadline là null nếu không nhắc đến hạn, để mảng rỗng nếu không có việc nào.
      """;

  private final GeminiProperties properties;
  private final ObjectMapper objectMapper;
  private final RestClient restClient;

  GeminiMinutesGenerator(
      GeminiProperties properties, ObjectMapper objectMapper, RestClient.Builder builder) {
    this.properties = properties;
    this.objectMapper = objectMapper;
    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    requestFactory.setConnectTimeout(Duration.ofSeconds(10));
    requestFactory.setReadTimeout(properties.timeout());
    this.restClient = builder.baseUrl(properties.baseUrl()).requestFactory(requestFactory).build();
  }

  @Override
  public GeneratedMinutes generate(String meetingTitle, List<TranscriptLine> lines) {
    if (properties.apiKey() == null || properties.apiKey().isBlank()) {
      throw new MinutesGenerationException("Gemini API key is not configured");
    }
    try {
      String response =
          restClient
              .post()
              .uri("/v1beta/models/{model}:generateContent", properties.model())
              .header("x-goog-api-key", properties.apiKey())
              .contentType(MediaType.APPLICATION_JSON)
              .body(requestBody(meetingTitle, lines))
              .retrieve()
              .body(String.class);
      return parse(response);
    } catch (RestClientException | JsonProcessingException exception) {
      throw new MinutesGenerationException(
          "Gemini request failed: " + exception.getMessage(), exception);
    }
  }

  private Map<String, Object> requestBody(String meetingTitle, List<TranscriptLine> lines) {
    String transcript =
        lines.stream()
            .map(line -> line.speakerName() + ": " + line.content())
            .collect(Collectors.joining("\n"));
    String prompt = "Tiêu đề cuộc họp: " + meetingTitle + "\n\nLời thoại:\n" + transcript;
    return Map.of(
        "systemInstruction", Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT))),
        "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
        "generationConfig",
            Map.of(
                "responseMimeType", "application/json",
                "responseSchema", schema(),
                "temperature", 0.2));
  }

  private static Map<String, Object> schema() {
    Map<String, Object> text = Map.of("type", "STRING");
    Map<String, Object> textList = Map.of("type", "ARRAY", "items", text);
    Map<String, Object> actionItem =
        Map.of(
            "type",
            "OBJECT",
            "properties",
            Map.of(
                "assignee", text,
                "task", text,
                "deadline", Map.of("type", "STRING", "nullable", true)),
            "required",
            List.of("assignee", "task"));
    return Map.of(
        "type",
        "OBJECT",
        "properties",
        Map.of(
            "summary_text", text,
            "discussion_points", textList,
            "decisions", textList,
            "action_items", Map.of("type", "ARRAY", "items", actionItem)),
        "required",
        List.of("summary_text", "discussion_points", "decisions", "action_items"));
  }

  private GeneratedMinutes parse(String response) throws JsonProcessingException {
    String text =
        objectMapper
            .readTree(response)
            .path("candidates")
            .path(0)
            .path("content")
            .path("parts")
            .path(0)
            .path("text")
            .asText("");
    if (text.isBlank()) {
      throw new MinutesGenerationException("Gemini returned an empty response");
    }
    JsonNode json = objectMapper.readTree(text);
    List<ActionItem> actionItems = new ArrayList<>();
    for (JsonNode item : json.path("action_items")) {
      JsonNode deadline = item.path("deadline");
      actionItems.add(
          new ActionItem(
              item.path("assignee").asText(""),
              item.path("task").asText(""),
              deadline.isNull() || deadline.isMissingNode() ? null : deadline.asText()));
    }
    return new GeneratedMinutes(
        json.path("summary_text").asText(""),
        new MinutesContent(
            strings(json.path("discussion_points")), strings(json.path("decisions")), actionItems));
  }

  private static List<String> strings(JsonNode array) {
    List<String> values = new ArrayList<>();
    for (JsonNode item : array) {
      values.add(item.asText());
    }
    return values;
  }
}
