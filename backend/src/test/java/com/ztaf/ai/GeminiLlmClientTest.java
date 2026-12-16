package com.ztaf.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiLlmClientTest {

    record SampleVerdict(String severity, int riskScore) {
    }

    @Test
    void generatesStructuredJsonFromGeminiResponse() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "gem-test-key"))
                .andExpect(jsonPath("$.generationConfig.responseMimeType").value("application/json"))
                .andRespond(withSuccess("""
                        {
                          "candidates": [
                            {
                              "content": {
                                "parts": [
                                  { "text": "{\\"severity\\":\\"CRITICAL\\",\\"riskScore\\":92}" }
                                ]
                              }
                            }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        GeminiLlmClient client = new GeminiLlmClient(
                builder,
                new ObjectMapper(),
                "https://generativelanguage.googleapis.com/v1beta",
                "gem-test-key",
                "gemini-2.5-flash"
        );

        Map<String, Object> schema = Map.of(
                "type", "OBJECT",
                "properties", Map.of(
                        "severity", Map.of("type", "STRING"),
                        "riskScore", Map.of("type", "INTEGER")
                )
        );

        SampleVerdict verdict = client.generateStructuredJson("System", "Evaluate IAM", schema, SampleVerdict.class);

        server.verify();
        assertThat(verdict.severity()).isEqualTo("CRITICAL");
        assertThat(verdict.riskScore()).isEqualTo(92);
    }
}
