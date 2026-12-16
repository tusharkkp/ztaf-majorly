package com.ztaf.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Generates vector embeddings using OpenRouter's OpenAI-compatible /embeddings endpoint.
 */
@Component
public class OpenRouterEmbeddingClient {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int expectedDimensions;

    public OpenRouterEmbeddingClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${ztaf.ai.openrouter.base-url:https://openrouter.ai/api/v1}") String baseUrl,
            @Value("${ztaf.ai.openrouter.api-key:}") String apiKey,
            @Value("${ztaf.ai.openrouter.embedding-model:openai/text-embedding-3-small}") String model,
            @Value("${ztaf.rag.embedding-dimensions:1536}") int expectedDimensions) {
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.expectedDimensions = expectedDimensions;
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public List<float[]> embedBatch(List<String> inputs) {
        if (!isConfigured()) {
            throw new IllegalStateException("OPENROUTER_API_KEY is not configured");
        }
        if (inputs == null || inputs.isEmpty()) {
            return List.of();
        }

        try {
            String requestBody = objectMapper.writeValueAsString(Map.of(
                    "model", model,
                    "input", inputs
            ));

            String responseJson = restClient.post()
                    .uri(baseUrl + "/embeddings")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(responseJson);
            JsonNode data = root.path("data");
            if (!data.isArray() || data.size() != inputs.size()) {
                throw new IllegalStateException("Unexpected OpenRouter embeddings response size");
            }

            List<IndexedVector> indexed = new ArrayList<>();
            for (JsonNode item : data) {
                int idx = item.path("index").asInt(indexed.size());
                JsonNode embNode = item.path("embedding");
                if (!embNode.isArray() || embNode.size() != expectedDimensions) {
                    throw new IllegalStateException(
                            "Expected embedding dimension " + expectedDimensions + " but got " + embNode.size()
                    );
                }
                float[] vector = new float[embNode.size()];
                for (int i = 0; i < embNode.size(); i++) {
                    vector[i] = (float) embNode.get(i).asDouble();
                }
                indexed.add(new IndexedVector(idx, vector));
            }
            indexed.sort(Comparator.comparingInt(IndexedVector::index));
            return indexed.stream().map(IndexedVector::vector).toList();
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("OpenRouter embedding request failed: " + ex.getMessage(), ex);
        }
    }

    public float[] embedSingle(String input) {
        return embedBatch(List.of(input)).getFirst();
    }

    private record IndexedVector(int index, float[] vector) {
    }
}
