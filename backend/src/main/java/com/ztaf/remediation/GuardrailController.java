package com.ztaf.remediation;

import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import com.ztaf.remediation.RemediationModels.UpdateGuardrailRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Allows reading and switching the active Zero Trust guardrail mode from the React UI.
 */
@RestController
@RequestMapping("/api/v1/guardrails")
public class GuardrailController {

    private final GuardrailPolicyService policyService;

    public GuardrailController(GuardrailPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public GuardrailPolicyDto getPolicy() {
        return policyService.getActivePolicy();
    }

    @PutMapping
    public ResponseEntity<?> updatePolicy(@Valid @RequestBody UpdateGuardrailRequest request) {
        try {
            return ResponseEntity.ok(policyService.updatePolicy(request));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}
