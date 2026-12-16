package com.ztaf.remediation;

import com.ztaf.domain.GuardrailPolicyEntity;
import com.ztaf.domain.RemediationActionEntity;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * DTOs for guardrail policy controls and allow-listed IAM remediation actions.
 */
public final class RemediationModels {

    private RemediationModels() {
    }

    public record GuardrailPolicyDto(
            String mode,
            int autoRemediateMaxRisk,
            String updatedBy,
            Instant updatedAt
    ) {
        public static GuardrailPolicyDto fromEntity(GuardrailPolicyEntity entity) {
            return new GuardrailPolicyDto(
                    entity.getMode(),
                    entity.getAutoRemediateMaxRisk(),
                    entity.getUpdatedBy(),
                    entity.getUpdatedAt()
            );
        }
    }

    public record UpdateGuardrailRequest(
            @NotBlank String mode,
            @Min(0) @Max(100) Integer autoRemediateMaxRisk,
            String updatedBy
    ) {
    }

    public record RemediationActionDto(
            Long id,
            Long findingId,
            String playbookName,
            String parameters,
            String guardrailMode,
            String status,
            String beforeState,
            String afterState,
            String approvedBy,
            String rejectedReason,
            Instant executedAt,
            Instant createdAt
    ) {
        public static RemediationActionDto fromEntity(RemediationActionEntity entity) {
            return new RemediationActionDto(
                    entity.getId(),
                    entity.getFindingId(),
                    entity.getPlaybookName(),
                    entity.getParameters(),
                    entity.getGuardrailMode(),
                    entity.getStatus(),
                    entity.getBeforeState(),
                    entity.getAfterState(),
                    entity.getApprovedBy(),
                    entity.getRejectedReason(),
                    entity.getExecutedAt(),
                    entity.getCreatedAt()
            );
        }
    }

    public record RemediationDecisionRequest(
            String actor,
            String reason
    ) {
    }
}
