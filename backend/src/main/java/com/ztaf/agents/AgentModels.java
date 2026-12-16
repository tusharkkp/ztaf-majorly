package com.ztaf.agents;

import com.ztaf.domain.IncidentFindingEntity;
import com.ztaf.rag.RagModels.PolicyCitation;
import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Structured output contracts and API DTOs for the 4-stage Multi-Agent Orchestrator.
 */
public final class AgentModels {

    private AgentModels() {
    }

    public record ThreatAssessment(
            boolean threatDetected,
            String threatCategory,
            String targetUser,
            String summary
    ) {
    }

    public record RiskVerdict(
            int riskScore,
            String severity,
            String blastRadius,
            String rationale
    ) {
    }

    public record ComplianceVerdict(
            List<String> violatedControls,
            String explanation
    ) {
    }

    public record RemediationPlan(
            String playbookName,
            Map<String, String> parameters,
            String rationale
    ) {
    }

    public record AgentReasoningStepDto(
            Long id,
            String agentName,
            int stepOrder,
            String decision,
            String rationale,
            List<PolicyCitation> citations,
            Instant createdAt
    ) {
    }

    public record IncidentSummaryDto(
            Long id,
            Long eventId,
            String title,
            String severity,
            int riskScore,
            String status,
            String summary,
            Instant createdAt
    ) {
        public static IncidentSummaryDto fromEntity(IncidentFindingEntity entity) {
            return new IncidentSummaryDto(
                    entity.getId(),
                    entity.getEventId(),
                    entity.getTitle(),
                    entity.getSeverity(),
                    entity.getRiskScore(),
                    entity.getStatus(),
                    entity.getSummary(),
                    entity.getCreatedAt()
            );
        }
    }

    public record IncidentDetailDto(
            IncidentSummaryDto finding,
            List<AgentReasoningStepDto> reasoningSteps,
            List<RemediationActionDto> remediations,
            SecurityEventDto event
    ) {
    }
}
