package com.ztaf.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Calls the Google Gemini generateContent REST API for text and schema-constrained JSON reasoning.
 */
@Component
public class GeminiLlmClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public GeminiLlmClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${ztaf.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${ztaf.ai.gemini.api-key:}") String apiKey,
            @Value("${ztaf.ai.gemini.model:gemini-2.5-flash}") String model) {
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public String generateText(String systemInstruction, String userPrompt) {
        return invokeGenerateContent(systemInstruction, userPrompt, null);
    }

    public <T> T generateStructuredJson(
            String systemInstruction,
            String userPrompt,
            Map<String, Object> responseSchema,
            Class<T> targetType) {
        String rawJson = invokeGenerateContent(systemInstruction, userPrompt, responseSchema);
        try {
            return objectMapper.readValue(rawJson, targetType);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse structured Gemini JSON response: " + ex.getMessage(), ex);
        }
    }

    private String invokeGenerateContent(
            String systemInstruction,
            String userPrompt,
            Map<String, Object> responseSchema) {
        if (!isConfigured()) {
            throw new IllegalStateException("GEMINI_API_KEY is not configured");
        }

        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            if (systemInstruction != null && !systemInstruction.isBlank()) {
                payload.put("systemInstruction", Map.of(
                        "parts", List.of(Map.of("text", systemInstruction))
                ));
            }
            payload.put("contents", List.of(Map.of(
                    "role", "user",
                    "parts", List.of(Map.of("text", userPrompt))
            )));

            Map<String, Object> genConfig = new LinkedHashMap<>();
            genConfig.put("temperature", 0.1);
            if (responseSchema != null) {
                genConfig.put("responseMimeType", "application/json");
                genConfig.put("responseSchema", responseSchema);
            }
            payload.put("generationConfig", genConfig);

            String endpoint = baseUrl + "/models/" + model + ":generateContent";
            String responseBody = restClient.post()
                    .uri(endpoint)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(objectMapper.writeValueAsString(payload))
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(responseBody);
            String text = root.path("candidates")
                    .path(0)
                    .path("content")
                    .path("parts")
                    .path(0)
                    .path("text")
                    .asText(null);

            if (text == null || text.isBlank()) {
                throw new IllegalStateException("Gemini API returned an empty candidate response");
            }
            return text;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Gemini API request failed: " + ex.getMessage(), ex);
        }
    }
}
