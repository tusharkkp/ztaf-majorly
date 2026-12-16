package com.ztaf.federation;

import com.ztaf.domain.FederatedSessionEntity;
import com.ztaf.domain.FederatedSessionRepository;
import com.ztaf.federation.FederationModels.FederatedSessionDto;
import com.ztaf.federation.FederationModels.FederatedSessionIssueResponse;
import com.ztaf.federation.FederationModels.JitAccessRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.sts.StsClient;
import software.amazon.awssdk.services.sts.model.AssumeRoleRequest;
import software.amazon.awssdk.services.sts.model.AssumeRoleResponse;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;

/**
 * Orchestrates Just-In-Time (JIT) AWS IAM role access requests under HITL guardrails
 * and issues time-limited Federated AWS Console URLs via STS AssumeRole.
 */
@Service
public class JitFederationService {

    private final FederatedSessionRepository repository;
    private final StsClient stsClient;
    private final SessionPolicyFactory policyFactory;
    private final AwsFederationUrlBuilder federationUrlBuilder;
    private final Clock clock;
    private final String allowedRolePrefix;

    @Autowired
    public JitFederationService(
            FederatedSessionRepository repository,
            StsClient stsClient,
            SessionPolicyFactory policyFactory,
            AwsFederationUrlBuilder federationUrlBuilder,
            @Value("${ztaf.aws.allowed-jit-role-prefix:ztaf-demo-}") String allowedRolePrefix) {
        this(repository, stsClient, policyFactory, federationUrlBuilder, Clock.systemUTC(), allowedRolePrefix);
    }

    JitFederationService(
            FederatedSessionRepository repository,
            StsClient stsClient,
            SessionPolicyFactory policyFactory,
            AwsFederationUrlBuilder federationUrlBuilder,
            Clock clock,
            String allowedRolePrefix) {
        this.repository = repository;
        this.stsClient = stsClient;
        this.policyFactory = policyFactory;
        this.federationUrlBuilder = federationUrlBuilder;
        this.clock = clock;
        this.allowedRolePrefix = allowedRolePrefix;
    }

    @Transactional(readOnly = true)
    public List<FederatedSessionDto> listSessions() {
        return repository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(FederatedSessionDto::fromEntity)
                .toList();
    }

    @Transactional
    public FederatedSessionDto requestAccess(JitAccessRequest request) {
        String roleName = extractAndValidateRoleName(request.roleArn());
        String scopedPolicy = policyFactory.buildPolicyJson(request.scopePreset());
        int riskScore = computeBaselineRiskScore(request.scopePreset(), request.durationSeconds(), roleName);

        String rationale = "Zero Trust JIT evaluation: requester '%s' requesting scoped preset '%s' on role '%s' for %d min (baseline risk %d/100; HITL approval required)."
                .formatted(request.requester(), request.scopePreset().toUpperCase(), roleName, request.durationSeconds() / 60, riskScore);

        FederatedSessionEntity entity = new FederatedSessionEntity();
        entity.setRequester(request.requester().trim());
        entity.setRoleArn(request.roleArn().trim());
        entity.setDurationSec(request.durationSeconds());
        entity.setRiskScore(riskScore);
        entity.setStatus("PENDING_APPROVAL");
        entity.setRationale(rationale);
        entity.setSessionName(buildSessionName(request.requester()));
        entity.setJustification(request.justification().trim());
        entity.setScopedPolicy(scopedPolicy);

        return FederatedSessionDto.fromEntity(repository.save(entity));
    }

    @Transactional
    public FederatedSessionIssueResponse approveSession(Long id, String approvedBy) {
        FederatedSessionEntity entity = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Federated session not found: " + id));

        if (!"PENDING_APPROVAL".equals(entity.getStatus())) {
            throw new IllegalStateException("Session " + id + " cannot be approved from status " + entity.getStatus());
        }

        AssumeRoleResponse assumeRoleResponse = stsClient.assumeRole(
                AssumeRoleRequest.builder()
                        .roleArn(entity.getRoleArn())
                        .roleSessionName(entity.getSessionName())
                        .durationSeconds(entity.getDurationSec())
                        .policy(entity.getScopedPolicy())
                        .build()
        );

        String federatedUrl = federationUrlBuilder.buildConsoleUrl(
                assumeRoleResponse.credentials(),
                entity.getDurationSec()
        );

        Instant now = Instant.now(clock);
        entity.setStatus("ACTIVE");
        entity.setApprovedBy(approvedBy == null || approvedBy.isBlank() ? "security-admin" : approvedBy.trim());
        entity.setExpiresAt(now.plusSeconds(entity.getDurationSec()));

        FederatedSessionDto dto = FederatedSessionDto.fromEntity(repository.save(entity));
        return new FederatedSessionIssueResponse(dto, federatedUrl);
    }

    @Transactional
    public FederatedSessionDto rejectSession(Long id, String rejectedBy, String reason) {
        FederatedSessionEntity entity = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Federated session not found: " + id));

        if (!"PENDING_APPROVAL".equals(entity.getStatus())) {
            throw new IllegalStateException("Session " + id + " cannot be rejected from status " + entity.getStatus());
        }

        String actor = (rejectedBy == null || rejectedBy.isBlank()) ? "security-admin" : rejectedBy.trim();
        String rejectReason = (reason == null || reason.isBlank()) ? "Rejected by HITL reviewer" : reason.trim();

        entity.setStatus("REJECTED");
        entity.setApprovedBy(actor);
        entity.setRejectedReason(rejectReason);

        return FederatedSessionDto.fromEntity(repository.save(entity));
    }

    private String extractAndValidateRoleName(String roleArn) {
        if (roleArn == null || !roleArn.startsWith("arn:aws") || !roleArn.contains(":role/")) {
            throw new IllegalArgumentException("Invalid AWS IAM Role ARN: " + roleArn);
        }
        String roleName = roleArn.substring(roleArn.lastIndexOf('/') + 1).trim();
        if (allowedRolePrefix != null && !allowedRolePrefix.isBlank() && !roleName.startsWith(allowedRolePrefix)) {
            throw new IllegalArgumentException(
                    "Role '" + roleName + "' violates JIT guardrail: only roles starting with '" + allowedRolePrefix + "' are permitted"
            );
        }
        return roleName;
    }

    private int computeBaselineRiskScore(String scopePreset, int durationSeconds, String roleName) {
        int score = "SECURITY_AUDIT".equalsIgnoreCase(scopePreset) ? 30 : 15;
        if (durationSeconds > 1800) {
            score += 10;
        }
        if (roleName.toLowerCase().contains("audit")) {
            score += 10;
        }
        return Math.min(100, score);
    }

    private String buildSessionName(String requester) {
        String sanitized = requester.replaceAll("[^a-zA-Z0-9+=,.@_-]", "-");
        String candidate = "ztaf-" + sanitized + "-" + Instant.now(clock).getEpochSecond();
        return candidate.length() > 64 ? candidate.substring(0, 64) : candidate;
    }
}
