package com.ztaf.api;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Provides health and MVP runtime configuration status for the UI.
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    private final String defaultMode;
    private final String awsRegion;

    public HealthController(
            @Value("${ztaf.guardrails.default-mode:HITL_APPROVAL}") String defaultMode,
            @Value("${ztaf.aws.region:us-east-1}") String awsRegion) {
        this.defaultMode = defaultMode;
        this.awsRegion = awsRegion;
    }

    @GetMapping
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "ztaf-backend",
                "scope", "AWS_IAM_AND_JIT_FEDERATION",
                "defaultGuardrailMode", defaultMode,
                "awsRegion", awsRegion,
                "timestamp", Instant.now().toString()
        );
    }
}
