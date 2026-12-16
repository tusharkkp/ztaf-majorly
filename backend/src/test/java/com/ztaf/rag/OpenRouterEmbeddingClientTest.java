package com.ztaf.rag;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class OpenRouterEmbeddingClientTest {

    @Test
    void embedsBatchAndParsesVectors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://openrouter.ai/api/v1/embeddings"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer or-test-key"))
                .andRespond(withSuccess("""
                        {
                          "data": [
                            { "index": 0, "embedding": [0.1, 0.2, 0.3] }
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        OpenRouterEmbeddingClient client = new OpenRouterEmbeddingClient(
                builder,
                new ObjectMapper(),
                "https://openrouter.ai/api/v1",
                "or-test-key",
                "openai/text-embedding-3-small",
                3
        );

        List<float[]> vectors = client.embedBatch(List.of("Zero Trust IAM"));

        server.verify();
        assertThat(vectors).hasSize(1);
        assertThat(vectors.getFirst()).containsExactly(0.1f, 0.2f, 0.3f);
    }
}
