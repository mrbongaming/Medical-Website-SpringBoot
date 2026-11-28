package com.example.backend.chat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Component
public class GeminiInteractionsClient {
    private static final String API_KEY_HEADER = "x-goog-api-key";

    private final RestClient client;
    private final String apiKey;
    private final String model;

    public GeminiInteractionsClient(
            @Value("${app.ai.gemini.base-url}") String baseUrl,
            @Value("${app.ai.gemini.api-key:}") String apiKey,
            @Value("${app.ai.gemini.model}") String model) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
    }

    public Optional<String> generate(String instructions, String input) {
        if (apiKey.isBlank()) return Optional.empty();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("system_instruction", instructions);
        body.put("input", input);
        body.put("store", false);

        try {
            var response = client.post()
                    .uri("/v1beta/interactions")
                    .header(API_KEY_HEADER, apiKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            var text = extractOutputText(response);
            if (text.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY, "Dịch vụ Gemini không trả về nội dung hợp lệ.");
            }
            return Optional.of(text);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Dịch vụ Gemini đang bận hoặc chưa được cấu hình đúng. Vui lòng thử lại sau.");
        }
    }

    private String extractOutputText(JsonNode response) {
        if (response == null) return "";
        var combined = new StringBuilder();
        for (var step : response.path("steps")) {
            if (!"model_output".equals(step.path("type").asText())) continue;
            for (var content : step.path("content")) {
                if ("text".equals(content.path("type").asText())) {
                    if (!combined.isEmpty()) combined.append('\n');
                    combined.append(content.path("text").asText());
                }
            }
        }
        return combined.toString().trim();
    }
}
