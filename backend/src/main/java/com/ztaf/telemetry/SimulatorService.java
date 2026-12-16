package com.ztaf.telemetry;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;
import com.ztaf.telemetry.TelemetryModels.SimulationRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Generates realistic EventBridge-wrapped CloudTrail IAM/STS events for instant MVP demos.
 */
@Service
public class SimulatorService {

    private final TelemetryIngestionService ingestionService;
    private final ObjectMapper objectMapper;

    public SimulatorService(TelemetryIngestionService ingestionService, ObjectMapper objectMapper) {
        this.ingestionService = ingestionService;
        this.objectMapper = objectMapper;
    }

    public SecurityEventDto simulate(SimulationRequest request) {
        String scenario = request.scenario().trim().toUpperCase();
        String targetUser = nonBlankOrDefault(request.targetUser(), "ztaf-demo-user");
        String actorArn = nonBlankOrDefault(request.actorArn(), "arn:aws:iam::123456789012:user/dev-operator");
        String sourceIp = nonBlankOrDefault(request.sourceIp(), "198.51.100.42");

        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("eventTime", Instant.now().toString());
        detail.put("sourceIPAddress", sourceIp);
        detail.put("userAgent", "aws-cli/2.17.0");
        detail.put("userIdentity", Map.of(
                "type", "IAMUser",
                "arn", actorArn,
                "userName", extractUserName(actorArn)
        ));

        String source = "iam.amazonaws.com";
        switch (scenario) {
            case "ATTACH_ADMIN_POLICY" -> {
                detail.put("eventSource", source);
                detail.put("eventName", "AttachUserPolicy");
                detail.put("requestParameters", Map.of(
                        "userName", targetUser,
                        "policyArn", "arn:aws:iam::aws:policy/AdministratorAccess"
                ));
            }
            case "INLINE_WILDCARD_POLICY" -> {
                detail.put("eventSource", source);
                detail.put("eventName", "PutUserPolicy");
                detail.put("requestParameters", Map.of(
                        "userName", targetUser,
                        "policyName", "emergency-wildcard-inline",
                        "policyDocument", "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":\"*\",\"Resource\":\"*\"}]}"
                ));
            }
            case "CREATE_ACCESS_KEY" -> {
                detail.put("eventSource", source);
                detail.put("eventName", "CreateAccessKey");
                detail.put("requestParameters", Map.of("userName", targetUser));
            }
            case "ANOMALOUS_ASSUME_ROLE" -> {
                source = "sts.amazonaws.com";
                detail.put("eventSource", source);
                detail.put("eventName", "AssumeRole");
                detail.put("sourceIPAddress", nonBlankOrDefault(request.sourceIp(), "203.0.113.99"));
                detail.put("requestParameters", Map.of(
                        "roleArn", "arn:aws:iam::123456789012:role/ztaf-demo-security-audit-role",
                        "roleSessionName", "unverified-offhours-session"
                ));
            }
            default -> throw new IllegalArgumentException("Unsupported simulation scenario: " + request.scenario());
        }

        Map<String, Object> envelope = Map.of(
                "version", "0",
                "source", "ANOMALOUS_ASSUME_ROLE".equals(scenario) ? "aws.sts" : "aws.iam",
                "detail-type", "AWS API Call via CloudTrail",
                "time", Instant.now().toString(),
                "detail", detail
        );

        try {
            String rawJson = objectMapper.writeValueAsString(envelope);
            return ingestionService.ingestRawJson(rawJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize simulated CloudTrail event", ex);
        }
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private String extractUserName(String arn) {
        int idx = arn.lastIndexOf('/');
        return idx >= 0 && idx + 1 < arn.length() ? arn.substring(idx + 1) : arn;
    }
}
