package com.example.backend.chat;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Component
public class OpenAiResponsesClient {
    private final RestClient client;
    private final String apiKey;
    private final String model;

    public OpenAiResponsesClient(
            @Value("${app.ai.openai.base-url}") String baseUrl,
            @Value("${app.ai.openai.api-key:}") String apiKey,
            @Value("${app.ai.openai.model}") String model) {
        this.client = RestClient.builder().baseUrl(baseUrl).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
    }

    public Optional<String> generate(String instructions, String input) {
        if (apiKey.isBlank()) return Optional.empty();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("instructions", instructions);
        body.put("input", input);
        body.put("max_output_tokens", 450);
        body.put("store", false);

        try {
            var response = client.post()
                    .uri("/v1/responses")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            var text = extractOutputText(response);
            if (text.isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY, "Dịch vụ AI không trả về nội dung hợp lệ.");
            }
            return Optional.of(text);
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Dịch vụ AI đang bận hoặc chưa được cấu hình đúng. Vui lòng thử lại sau.");
        }
    }

    private String extractOutputText(JsonNode response) {
        if (response == null) return "";
        var combined = new StringBuilder();
        for (var output : response.path("output")) {
            for (var content : output.path("content")) {
                if ("output_text".equals(content.path("type").asText())) {
                    if (!combined.isEmpty()) combined.append('\n');
                    combined.append(content.path("text").asText());
                }
            }
        }
        return combined.toString().trim();
    }
}
