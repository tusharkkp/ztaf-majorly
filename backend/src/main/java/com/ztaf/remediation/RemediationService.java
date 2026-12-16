package com.ztaf.remediation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.domain.IncidentFindingRepository;
import com.ztaf.domain.RemediationActionEntity;
import com.ztaf.domain.RemediationActionRepository;
import com.ztaf.remediation.IamPlaybookExecutor.ExecutionResult;
import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Coordinates HITL approval, automated execution, rejection, and audit state persistence.
 */
@Service
public class RemediationService {

    private final RemediationActionRepository actionRepository;
    private final IncidentFindingRepository findingRepository;
    private final IamPlaybookExecutor playbookExecutor;
    private final ObjectMapper objectMapper;

    public RemediationService(
            RemediationActionRepository actionRepository,
            IncidentFindingRepository findingRepository,
            IamPlaybookExecutor playbookExecutor,
            ObjectMapper objectMapper) {
        this.actionRepository = actionRepository;
        this.findingRepository = findingRepository;
        this.playbookExecutor = playbookExecutor;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<RemediationActionDto> listActions() {
        return actionRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(RemediationActionDto::fromEntity)
                .toList();
    }

    @Transactional
    public RemediationActionDto approveAndExecute(Long actionId, String approvedBy) {
        RemediationActionEntity action = actionRepository.findById(actionId)
                .orElseThrow(() -> new NoSuchElementException("Remediation action not found: " + actionId));

        if (!"PENDING_APPROVAL".equals(action.getStatus()) && !"OBSERVED_ONLY".equals(action.getStatus())) {
            throw new IllegalStateException("Action " + actionId + " cannot be approved from status " + action.getStatus());
        }

        String actor = (approvedBy == null || approvedBy.isBlank()) ? "security-admin" : approvedBy.trim();
        return executeAction(action, actor);
    }

    @Transactional
    public RemediationActionDto executeAction(RemediationActionEntity action, String actor) {
        action.setApprovedBy(actor);
        action.setExecutedAt(Instant.now());

        try {
            ExecutionResult result = playbookExecutor.execute(action.getPlaybookName(), action.getParameters());
            action.setBeforeState(result.beforeStateJson());
            action.setAfterState(result.afterStateJson());
            action.setStatus("EXECUTED");

            findingRepository.findById(action.getFindingId()).ifPresent(finding -> {
                finding.setStatus("REMEDIATED");
                findingRepository.save(finding);
            });
        } catch (Exception ex) {
            action.setStatus("FAILED");
            action.setAfterState(serializeError(ex.getMessage()));
        }

        return RemediationActionDto.fromEntity(actionRepository.save(action));
    }

    @Transactional
    public RemediationActionDto reject(Long actionId, String rejectedBy, String reason) {
        RemediationActionEntity action = actionRepository.findById(actionId)
                .orElseThrow(() -> new NoSuchElementException("Remediation action not found: " + actionId));

        if (!"PENDING_APPROVAL".equals(action.getStatus()) && !"OBSERVED_ONLY".equals(action.getStatus())) {
            throw new IllegalStateException("Action " + actionId + " cannot be rejected from status " + action.getStatus());
        }

        action.setApprovedBy((rejectedBy == null || rejectedBy.isBlank()) ? "security-admin" : rejectedBy.trim());
        action.setRejectedReason((reason == null || reason.isBlank()) ? "Rejected by HITL reviewer" : reason.trim());
        action.setStatus("REJECTED");

        findingRepository.findById(action.getFindingId()).ifPresent(finding -> {
            finding.setStatus("DISMISSED");
            findingRepository.save(finding);
        });

        return RemediationActionDto.fromEntity(actionRepository.save(action));
    }

    private String serializeError(String message) {
        try {
            return objectMapper.writeValueAsString(Map.of("error", message == null ? "Execution failed" : message));
        } catch (JsonProcessingException ex) {
            return "{\"error\":\"Execution failed\"}";
        }
    }
}
