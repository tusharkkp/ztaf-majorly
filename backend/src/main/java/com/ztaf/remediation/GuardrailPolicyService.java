package com.ztaf.remediation;

import com.ztaf.domain.GuardrailPolicyEntity;
import com.ztaf.domain.GuardrailPolicyRepository;
import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import com.ztaf.remediation.RemediationModels.UpdateGuardrailRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;

/**
 * Manages the active Zero Trust guardrail policy (OBSERVE_ONLY, HITL_APPROVAL, AUTO_REMEDIATE).
 */
@Service
public class GuardrailPolicyService {

    private static final Set<String> VALID_MODES = Set.of("OBSERVE_ONLY", "HITL_APPROVAL", "AUTO_REMEDIATE");

    private final GuardrailPolicyRepository repository;
    private final String defaultMode;

    public GuardrailPolicyService(
            GuardrailPolicyRepository repository,
            @Value("${ztaf.guardrails.default-mode:HITL_APPROVAL}") String defaultMode) {
        this.repository = repository;
        this.defaultMode = defaultMode;
    }

    @Transactional(readOnly = true)
    public GuardrailPolicyDto getActivePolicy() {
        return repository.findFirstByOrderByIdAsc()
                .map(GuardrailPolicyDto::fromEntity)
                .orElseGet(() -> new GuardrailPolicyDto(defaultMode, 75, "system-default", Instant.now()));
    }

    @Transactional
    public GuardrailPolicyDto updatePolicy(UpdateGuardrailRequest request) {
        String normalizedMode = request.mode().trim().toUpperCase();
        if (!VALID_MODES.contains(normalizedMode)) {
            throw new IllegalArgumentException(
                    "Invalid guardrail mode: " + request.mode() + " (expected OBSERVE_ONLY, HITL_APPROVAL, or AUTO_REMEDIATE)"
            );
        }

        GuardrailPolicyEntity entity = repository.findFirstByOrderByIdAsc().orElseGet(GuardrailPolicyEntity::new);
        entity.setMode(normalizedMode);
        if (request.autoRemediateMaxRisk() != null) {
            entity.setAutoRemediateMaxRisk(request.autoRemediateMaxRisk());
        } else if (entity.getAutoRemediateMaxRisk() == null) {
            entity.setAutoRemediateMaxRisk(75);
        }
        entity.setUpdatedBy(request.updatedBy() == null || request.updatedBy().isBlank()
                ? "security-admin"
                : request.updatedBy().trim());
        entity.setUpdatedAt(Instant.now());

        return GuardrailPolicyDto.fromEntity(repository.save(entity));
    }
}
