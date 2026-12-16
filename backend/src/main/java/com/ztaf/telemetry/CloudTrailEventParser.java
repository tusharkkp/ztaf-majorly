package com.ztaf.telemetry;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.telemetry.TelemetryModels.ParsedTelemetryEvent;
import org.springframework.stereotype.Component;

/**
 * Normalizes EventBridge-wrapped CloudTrail IAM/STS events and direct CloudTrail payloads.
 */
@Component
public class CloudTrailEventParser {

    private final ObjectMapper objectMapper;

    public CloudTrailEventParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParsedTelemetryEvent parse(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            JsonNode detail = root.has("detail") && root.get("detail").isObject()
                    ? root.get("detail")
                    : root;

            String eventSource = firstNonBlank(
                    detail.path("eventSource").asText(null),
                    root.path("source").asText(null),
                    "aws.iam"
            );
            String eventName = firstNonBlank(
                    detail.path("eventName").asText(null),
                    root.path("detail-type").asText(null),
                    "UnknownIamEvent"
            );

            JsonNode userIdentity = detail.path("userIdentity");
            String actorArn = firstNonBlank(
                    userIdentity.path("arn").asText(null),
                    userIdentity.path("principalId").asText(null),
                    "unknown-actor"
            );

            JsonNode reqParams = detail.path("requestParameters");
            String targetArn = firstNonBlank(
                    reqParams.path("roleArn").asText(null),
                    reqParams.path("userName").asText(null),
                    reqParams.path("roleName").asText(null),
                    reqParams.path("policyArn").asText(null),
                    null
            );

            String sourceIp = firstNonBlank(
                    detail.path("sourceIPAddress").asText(null),
                    "unknown"
            );

            return new ParsedTelemetryEvent(eventSource, eventName, actorArn, targetArn, sourceIp, rawJson);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid CloudTrail JSON telemetry payload", ex);
        }
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c;
            }
        }
        return null;
    }
}
