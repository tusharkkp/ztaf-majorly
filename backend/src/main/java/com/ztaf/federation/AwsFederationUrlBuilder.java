package com.ztaf.federation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import software.amazon.awssdk.services.sts.model.Credentials;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Exchanges temporary AWS STS credentials at the AWS Sign-In Federation endpoint
 * to construct a time-limited AWS Management Console federated URL.
 */
@Component
public class AwsFederationUrlBuilder {

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String federationEndpoint;
    private final String consoleDestination;
    private final String issuer;

    public AwsFederationUrlBuilder(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${ztaf.aws.federation-endpoint:https://signin.aws.amazon.com/federation}") String federationEndpoint,
            @Value("${ztaf.aws.console-destination:https://console.aws.amazon.com/}") String consoleDestination,
            @Value("${ztaf.aws.federation-issuer:ztaf-zero-trust-broker}") String issuer) {
        this.restClient = restClientBuilder.build();
        this.objectMapper = objectMapper;
        this.federationEndpoint = federationEndpoint;
        this.consoleDestination = consoleDestination;
        this.issuer = issuer;
    }

    public String buildConsoleUrl(Credentials credentials, int durationSeconds) {
        try {
            String sessionJson = objectMapper.writeValueAsString(Map.of(
                    "sessionId", credentials.accessKeyId(),
                    "sessionKey", credentials.secretAccessKey(),
                    "sessionToken", credentials.sessionToken()
            ));

            String tokenUrl = federationEndpoint
                    + "?Action=getSigninToken"
                    + "&SessionDuration=" + durationSeconds
                    + "&Session=" + urlEncode(sessionJson);

            String responseBody = restClient.get()
                    .uri(URI.create(tokenUrl))
                    .retrieve()
                    .body(String.class);

            JsonNode root = objectMapper.readTree(responseBody);
            String signinToken = root.path("SigninToken").asText(null);
            if (signinToken == null || signinToken.isBlank()) {
                throw new IllegalStateException("AWS Federation endpoint did not return a SigninToken");
            }

            return federationEndpoint
                    + "?Action=login"
                    + "&Issuer=" + urlEncode(issuer)
                    + "&Destination=" + urlEncode(consoleDestination)
                    + "&SigninToken=" + urlEncode(signinToken);
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to build AWS Federated Console URL: " + ex.getMessage(), ex);
        }
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
