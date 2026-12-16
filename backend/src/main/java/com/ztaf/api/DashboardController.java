package com.ztaf.api;

import com.ztaf.domain.FederatedSessionRepository;
import com.ztaf.domain.IncidentFindingEntity;
import com.ztaf.domain.IncidentFindingRepository;
import com.ztaf.domain.RemediationActionEntity;
import com.ztaf.domain.RemediationActionRepository;
import com.ztaf.domain.SecurityEventRepository;
import com.ztaf.rag.KnowledgeVectorRepository;
import com.ztaf.remediation.GuardrailPolicyService;
import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Aggregates live Zero Trust posture, incident, HITL queue, JIT session, and RAG metrics for the Overview Dashboard.
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    public record DashboardSummaryDto(
            String guardrailMode,
            int autoRemediateMaxRisk,
            long totalEvents,
            long openIncidents,
            long criticalIncidents,
            long pendingRemediations,
            long executedRemediations,
            long pendingFederatedSessions,
            long activeFederatedSessions,
            long indexedKnowledgeChunks
    ) {
    }

    private final SecurityEventRepository eventRepository;
    private final IncidentFindingRepository findingRepository;
    private final RemediationActionRepository actionRepository;
    private final FederatedSessionRepository sessionRepository;
    private final KnowledgeVectorRepository vectorRepository;
    private final GuardrailPolicyService guardrailPolicyService;

    public DashboardController(
            SecurityEventRepository eventRepository,
            IncidentFindingRepository findingRepository,
            RemediationActionRepository actionRepository,
            FederatedSessionRepository sessionRepository,
            KnowledgeVectorRepository vectorRepository,
            GuardrailPolicyService guardrailPolicyService) {
        this.eventRepository = eventRepository;
        this.findingRepository = findingRepository;
        this.actionRepository = actionRepository;
        this.sessionRepository = sessionRepository;
        this.vectorRepository = vectorRepository;
        this.guardrailPolicyService = guardrailPolicyService;
    }

    @GetMapping("/summary")
    public DashboardSummaryDto getSummary() {
        GuardrailPolicyDto policy = guardrailPolicyService.getActivePolicy();
        List<IncidentFindingEntity> findings = findingRepository.findTop50ByOrderByCreatedAtDesc();
        List<RemediationActionEntity> actions = actionRepository.findTop50ByOrderByCreatedAtDesc();
        var sessions = sessionRepository.findTop50ByOrderByCreatedAtDesc();

        long openIncidents = findings.stream().filter(f -> "OPEN".equals(f.getStatus())).count();
        long criticalIncidents = findings.stream()
                .filter(f -> "OPEN".equals(f.getStatus()) && "CRITICAL".equals(f.getSeverity()))
                .count();
        long pendingRemediations = actions.stream().filter(a -> "PENDING_APPROVAL".equals(a.getStatus())).count();
        long executedRemediations = actions.stream().filter(a -> "EXECUTED".equals(a.getStatus())).count();
        long pendingSessions = sessions.stream().filter(s -> "PENDING_APPROVAL".equals(s.getStatus())).count();
        long activeSessions = sessions.stream().filter(s -> "ACTIVE".equals(s.getStatus())).count();
        long chunkCount = vectorRepository.listChunks().size();

        return new DashboardSummaryDto(
                policy.mode(),
                policy.autoRemediateMaxRisk(),
                eventRepository.count(),
                openIncidents,
                criticalIncidents,
                pendingRemediations,
                executedRemediations,
                pendingSessions,
                activeSessions,
                chunkCount
        );
    }
}
