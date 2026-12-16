package com.ztaf.federation;

import com.ztaf.domain.FederatedSessionEntity;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * DTOs for Just-In-Time (JIT) AWS Console Federated Access requests and approvals.
 */
public final class FederationModels {

    private FederationModels() {
    }

    public record JitAccessRequest(
            @NotBlank String requester,
            @NotBlank String roleArn,
            @Min(900) @Max(3600) int durationSeconds,
            @NotBlank String scopePreset,
            @NotBlank String justification
    ) {
    }

    public record HitlDecisionRequest(
            String actor,
            String reason
    ) {
    }

    public record FederatedSessionDto(
            Long id,
            String requester,
            String roleArn,
            int durationSec,
            int riskScore,
            String status,
            String rationale,
            String sessionName,
            String justification,
            String scopedPolicy,
            String approvedBy,
            String rejectedReason,
            Instant expiresAt,
            Instant createdAt
    ) {
        public static FederatedSessionDto fromEntity(FederatedSessionEntity entity) {
            return new FederatedSessionDto(
                    entity.getId(),
                    entity.getRequester(),
                    entity.getRoleArn(),
                    entity.getDurationSec(),
                    entity.getRiskScore(),
                    entity.getStatus(),
                    entity.getRationale(),
                    entity.getSessionName(),
                    entity.getJustification(),
                    entity.getScopedPolicy(),
                    entity.getApprovedBy(),
                    entity.getRejectedReason(),
                    entity.getExpiresAt(),
                    entity.getCreatedAt()
            );
        }
    }

    /**
     * Contains the one-time Federated AWS Console URL returned upon HITL approval.
     * The URL and underlying STS credentials are never stored in the database.
     */
    public record FederatedSessionIssueResponse(
            FederatedSessionDto session,
            String federatedUrl
    ) {
    }
}
