package com.ztaf.agents;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.agents.AgentModels.AgentReasoningStepDto;
import com.ztaf.agents.AgentModels.ComplianceVerdict;
import com.ztaf.agents.AgentModels.IncidentDetailDto;
import com.ztaf.agents.AgentModels.IncidentSummaryDto;
import com.ztaf.agents.AgentModels.RemediationPlan;
import com.ztaf.agents.AgentModels.RiskVerdict;
import com.ztaf.agents.AgentModels.ThreatAssessment;
import com.ztaf.ai.GeminiLlmClient;
import com.ztaf.domain.AgentReasoningStepEntity;
import com.ztaf.domain.AgentReasoningStepRepository;
import com.ztaf.domain.IncidentFindingEntity;
import com.ztaf.domain.IncidentFindingRepository;
import com.ztaf.domain.RemediationActionEntity;
import com.ztaf.domain.RemediationActionRepository;
import com.ztaf.domain.SecurityEventEntity;
import com.ztaf.domain.SecurityEventRepository;
import com.ztaf.rag.RagModels.PolicyCitation;
import com.ztaf.rag.RagSearchService;
import com.ztaf.remediation.GuardrailPolicyService;
import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import com.ztaf.remediation.RemediationService;
import com.ztaf.telemetry.TelemetryIngestedEvent;
import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;
import com.ztaf.telemetry.TelemetryStreamService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;

/**
 * Coordinates the 4-stage Zero Trust AI Agent pipeline:
 * 1) IdentityThreatAgent -> 2) ContinuousRiskAgent -> 3) ComplianceRagAgent -> 4) DecisionRemediationAgent.
 */
@Service
public class AgentOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(AgentOrchestratorService.class);

    private final GeminiLlmClient geminiClient;
    private final RagSearchService ragSearchService;
    private final IncidentFindingRepository findingRepository;
    private final AgentReasoningStepRepository stepRepository;
    private final RemediationActionRepository actionRepository;
    private final SecurityEventRepository eventRepository;
    private final GuardrailPolicyService guardrailPolicyService;
    private final RemediationService remediationService;
    private final TelemetryStreamService streamService;
    private final ObjectMapper objectMapper;

    public AgentOrchestratorService(
            GeminiLlmClient geminiClient,
            RagSearchService ragSearchService,
            IncidentFindingRepository findingRepository,
            AgentReasoningStepRepository stepRepository,
            RemediationActionRepository actionRepository,
            SecurityEventRepository eventRepository,
            GuardrailPolicyService guardrailPolicyService,
            RemediationService remediationService,
            TelemetryStreamService streamService,
            ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.ragSearchService = ragSearchService;
        this.findingRepository = findingRepository;
        this.stepRepository = stepRepository;
        this.actionRepository = actionRepository;
        this.eventRepository = eventRepository;
        this.guardrailPolicyService = guardrailPolicyService;
        this.remediationService = remediationService;
        this.streamService = streamService;
        this.objectMapper = objectMapper;
    }

    @EventListener
    @Transactional
    public void onTelemetryIngested(TelemetryIngestedEvent ingestedEvent) {
        analyzeEvent(ingestedEvent.securityEvent());
    }

    @Transactional
    public IncidentDetailDto analyzeEventById(Long eventId) {
        SecurityEventEntity event = eventRepository.findById(eventId)
                .orElseThrow(() -> new NoSuchElementException("Security event not found: " + eventId));
        return analyzeEvent(event);
    }

    @Transactional
    public IncidentDetailDto analyzeEvent(SecurityEventEntity event) {
        JsonNode detail = extractDetail(event.getRawPayload());
        JsonNode reqParams = detail.path("requestParameters");

        // Stage 1: Identity & Threat Detection Agent
        ThreatAssessment threat = runIdentityThreatAgent(event, reqParams);

        // Stage 2: Continuous Risk Assessment Agent
        RiskVerdict risk = runContinuousRiskAgent(event, reqParams, threat);

        // Stage 3: Policy Compliance & RAG Agent
        String ragQuery = buildRagQuery(event, threat, risk);
        List<PolicyCitation> citations = ragSearchService.retrieve(ragQuery, 4).citations();
        ComplianceVerdict compliance = runComplianceRagAgent(event, threat, risk, citations);

        // Stage 4: Decision & Remediation Planner Agent
        RemediationPlan plan = runDecisionRemediationAgent(event, reqParams, threat, risk);

        // Persist finding
        IncidentFindingEntity finding = new IncidentFindingEntity();
        finding.setEventId(event.getId());
        finding.setTitle(buildFindingTitle(event, threat));
        finding.setSeverity(risk.severity());
        finding.setRiskScore(risk.riskScore());
        finding.setStatus("OPEN");
        finding.setSummary(compliance.explanation());
        IncidentFindingEntity savedFinding = findingRepository.save(finding);

        // Persist 4 explainable reasoning steps
        AgentReasoningStepEntity step1 = saveStep(savedFinding.getId(), "IdentityThreatAgent", 1,
                threat.threatCategory(), threat.summary(), List.of());
        AgentReasoningStepEntity step2 = saveStep(savedFinding.getId(), "ContinuousRiskAgent", 2,
                risk.severity() + " (" + risk.riskScore() + "/100)", risk.rationale(), List.of());
        AgentReasoningStepEntity step3 = saveStep(savedFinding.getId(), "ComplianceRagAgent", 3,
                String.join(", ", compliance.violatedControls()), compliance.explanation(), citations);
        AgentReasoningStepEntity step4 = saveStep(savedFinding.getId(), "DecisionRemediationAgent", 4,
                plan.playbookName(), plan.rationale(), List.of());

        // Create & route remediation action under active guardrail mode
        List<RemediationActionDto> remediations = List.of();
        if (!"NO_ACTION".equals(plan.playbookName())) {
            GuardrailPolicyDto policy = guardrailPolicyService.getActivePolicy();
            RemediationActionEntity action = new RemediationActionEntity();
            action.setFindingId(savedFinding.getId());
            action.setPlaybookName(plan.playbookName());
            action.setParameters(toJson(plan.parameters()));
            action.setGuardrailMode(policy.mode());

            if ("OBSERVE_ONLY".equals(policy.mode())) {
                action.setStatus("OBSERVED_ONLY");
                action = actionRepository.save(action);
                remediations = List.of(RemediationActionDto.fromEntity(action));
            } else if ("AUTO_REMEDIATE".equals(policy.mode()) && risk.riskScore() <= policy.autoRemediateMaxRisk()) {
                action.setStatus("PENDING_APPROVAL");
                action = actionRepository.save(action);
                RemediationActionDto executed = remediationService.executeAction(action, "auto-remediate-agent");
                remediations = List.of(executed);
            } else {
                action.setStatus("PENDING_APPROVAL");
                action = actionRepository.save(action);
                remediations = List.of(RemediationActionDto.fromEntity(action));
            }
        }

        IncidentSummaryDto summaryDto = IncidentSummaryDto.fromEntity(findingRepository.findById(savedFinding.getId()).orElse(savedFinding));
        streamService.publishEvent("incident-created", summaryDto);

        return new IncidentDetailDto(
                summaryDto,
                List.of(toStepDto(step1), toStepDto(step2), toStepDto(step3), toStepDto(step4)),
                remediations,
                SecurityEventDto.fromEntity(event)
        );
    }

    @Transactional(readOnly = true)
    public List<IncidentSummaryDto> listIncidents() {
        return findingRepository.findTop50ByOrderByCreatedAtDesc().stream()
                .map(IncidentSummaryDto::fromEntity)
                .toList();
    }

    @Transactional(readOnly = true)
    public IncidentDetailDto getIncidentDetail(Long id) {
        IncidentFindingEntity finding = findingRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Incident finding not found: " + id));
        List<AgentReasoningStepDto> steps = stepRepository.findByFindingIdOrderByStepOrderAsc(id).stream()
                .map(this::toStepDto)
                .toList();
        List<RemediationActionDto> remediations = actionRepository.findByFindingIdOrderByCreatedAtDesc(id).stream()
                .map(RemediationActionDto::fromEntity)
                .toList();
        SecurityEventDto eventDto = finding.getEventId() == null ? null :
                eventRepository.findById(finding.getEventId()).map(SecurityEventDto::fromEntity).orElse(null);

        return new IncidentDetailDto(
                IncidentSummaryDto.fromEntity(finding),
                steps,
                remediations,
                eventDto
        );
    }

    private ThreatAssessment runIdentityThreatAgent(SecurityEventEntity event, JsonNode reqParams) {
        String defaultTarget = firstNonBlank(
                reqParams.path("userName").asText(null),
                event.getTargetArn(),
                "ztaf-demo-user"
        );

        if (geminiClient.isConfigured()) {
            try {
                Map<String, Object> schema = Map.of(
                        "type", "OBJECT",
                        "properties", Map.of(
                                "threatDetected", Map.of("type", "BOOLEAN"),
                                "threatCategory", Map.of("type", "STRING"),
                                "targetUser", Map.of("type", "STRING"),
                                "summary", Map.of("type", "STRING")
                        ),
                        "required", List.of("threatDetected", "threatCategory", "targetUser", "summary")
                );
                String sys = "You are IdentityThreatAgent in an AWS IAM Zero Trust framework. Identify the threat category and affected identity.";
                String user = "Event: %s (%s), Actor: %s, Target: %s, IP: %s\nPayload: %s"
                        .formatted(event.getEventName(), event.getEventSource(), event.getActorArn(),
                                event.getTargetArn(), event.getSourceIp(), event.getRawPayload());
                return geminiClient.generateStructuredJson(sys, user, schema, ThreatAssessment.class);
            } catch (Exception ex) {
                log.warn("Gemini IdentityThreatAgent fallback triggered: {}", ex.getMessage());
            }
        }

        return switch (event.getEventName()) {
            case "AttachUserPolicy" -> new ThreatAssessment(
                    true,
                    "PRIVILEGE_ESCALATION_MANAGED_POLICY",
                    defaultTarget,
                    "Actor '%s' attached managed policy '%s' to user '%s' from IP %s."
                            .formatted(event.getActorArn(), reqParams.path("policyArn").asText("unknown"), defaultTarget, event.getSourceIp())
            );
            case "PutUserPolicy" -> new ThreatAssessment(
                    true,
                    "PRIVILEGE_ESCALATION_INLINE_WILDCARD",
                    defaultTarget,
                    "Actor '%s' embedded inline policy '%s' on user '%s' from IP %s."
                            .formatted(event.getActorArn(), reqParams.path("policyName").asText("inline"), defaultTarget, event.getSourceIp())
            );
            case "CreateAccessKey" -> new ThreatAssessment(
                    true,
                    "STANDING_CREDENTIAL_PROVISIONING",
                    defaultTarget,
                    "Long-lived static IAM access key created for '%s' by '%s' instead of temporary STS federation."
                            .formatted(defaultTarget, event.getActorArn())
            );
            case "AssumeRole" -> new ThreatAssessment(
                    true,
                    "ANOMALOUS_STS_FEDERATION_OR_ASSUME_ROLE",
                    defaultTarget,
                    "STS AssumeRole invoked from source IP '%s' targeting '%s'."
                            .formatted(event.getSourceIp(), event.getTargetArn())
            );
            default -> new ThreatAssessment(
                    false,
                    "IAM_TELEMETRY_OBSERVATION",
                    defaultTarget,
                    "Observed IAM event '%s' on '%s'.".formatted(event.getEventName(), defaultTarget)
            );
        };
    }

    private RiskVerdict runContinuousRiskAgent(SecurityEventEntity event, JsonNode reqParams, ThreatAssessment threat) {
        if (geminiClient.isConfigured()) {
            try {
                Map<String, Object> schema = Map.of(
                        "type", "OBJECT",
                        "properties", Map.of(
                                "riskScore", Map.of("type", "INTEGER"),
                                "severity", Map.of("type", "STRING"),
                                "blastRadius", Map.of("type", "STRING"),
                                "rationale", Map.of("type", "STRING")
                        ),
                        "required", List.of("riskScore", "severity", "blastRadius", "rationale")
                );
                String sys = "You are ContinuousRiskAgent. Score AWS IAM risk 0-100 and classify severity as CRITICAL, HIGH, MEDIUM, or LOW.";
                String user = "Event: %s, ThreatCategory: %s, Summary: %s, Target: %s, IP: %s"
                        .formatted(event.getEventName(), threat.threatCategory(), threat.summary(),
                                threat.targetUser(), event.getSourceIp());
                RiskVerdict verdict = geminiClient.generateStructuredJson(sys, user, schema, RiskVerdict.class);
                int clamped = Math.max(0, Math.min(100, verdict.riskScore()));
                return new RiskVerdict(clamped, normalizeSeverity(verdict.severity()), verdict.blastRadius(), verdict.rationale());
            } catch (Exception ex) {
                log.warn("Gemini ContinuousRiskAgent fallback triggered: {}", ex.getMessage());
            }
        }

        String policyArn = reqParams.path("policyArn").asText("");
        String policyDoc = reqParams.path("policyDocument").asText("");
        if ("AttachUserPolicy".equals(event.getEventName()) && policyArn.contains("AdministratorAccess")) {
            return new RiskVerdict(92, "CRITICAL", "ACCOUNT_WIDE_ADMIN",
                    "Attaching AdministratorAccess grants unrestricted control over the AWS account (blast radius: full account).");
        }
        if ("PutUserPolicy".equals(event.getEventName()) && (policyDoc.contains("\"*\"") || policyDoc.contains("iam:*"))) {
            return new RiskVerdict(95, "CRITICAL", "WILDCARD_IAM_CONTROL",
                    "Wildcard inline policy bypasses managed policy oversight and enables full privilege escalation.");
        }
        if ("CreateAccessKey".equals(event.getEventName())) {
            return new RiskVerdict(72, "HIGH", "LONG_LIVED_STATIC_CREDENTIAL",
                    "Static IAM access keys do not expire automatically and increase credential exfiltration exposure.");
        }
        if ("AssumeRole".equals(event.getEventName())) {
            return new RiskVerdict(68, "HIGH", "SUSPICIOUS_SESSION_CONTEXT",
                    "STS AssumeRole originated from untrusted/anomalous IP " + event.getSourceIp() + " requiring trust verification.");
        }
        return new RiskVerdict(35, "LOW", "SCOPED_IAM_EVENT",
                "Standard IAM event without immediate privilege escalation markers.");
    }

    private ComplianceVerdict runComplianceRagAgent(
            SecurityEventEntity event,
            ThreatAssessment threat,
            RiskVerdict risk,
            List<PolicyCitation> citations) {
        String citationContext = citations.isEmpty()
                ? "No indexed RAG chunks available yet; applying baseline NIST SP 800-207 least-privilege principles."
                : citations.stream()
                        .map(c -> "[%s | %s] %s".formatted(c.standardName(), c.sectionTitle(), c.snippet()))
                        .collect(Collectors.joining("\n\n"));

        if (geminiClient.isConfigured() && !citations.isEmpty()) {
            try {
                Map<String, Object> schema = Map.of(
                        "type", "OBJECT",
                        "properties", Map.of(
                                "violatedControls", Map.of("type", "ARRAY", "items", Map.of("type", "STRING")),
                                "explanation", Map.of("type", "STRING")
                        ),
                        "required", List.of("violatedControls", "explanation")
                );
                String sys = "You are ComplianceRagAgent. Explain which Zero Trust controls are violated using ONLY the retrieved policy context.";
                String user = "Event: %s (%s), Risk: %d/100 (%s)\nThreat: %s\n\nPolicy Context:\n%s"
                        .formatted(event.getEventName(), threat.threatCategory(), risk.riskScore(),
                                risk.severity(), threat.summary(), citationContext);
                return geminiClient.generateStructuredJson(sys, user, schema, ComplianceVerdict.class);
            } catch (Exception ex) {
                log.warn("Gemini ComplianceRagAgent fallback triggered: {}", ex.getMessage());
            }
        }

        List<String> controls = citations.isEmpty()
                ? List.of("NIST SP 800-207 Tenet 3 & 4", "AWS IAM Least Privilege")
                : citations.stream().map(c -> c.standardName() + " — " + c.sectionTitle()).limit(3).toList();

        String explanation = "%s Risk scored %d/100 (%s). Grounded controls: %s."
                .formatted(threat.summary(), risk.riskScore(), risk.severity(), String.join("; ", controls));
        return new ComplianceVerdict(controls, explanation);
    }

    private RemediationPlan runDecisionRemediationAgent(
            SecurityEventEntity event,
            JsonNode reqParams,
            ThreatAssessment threat,
            RiskVerdict risk) {
        String userName = firstNonBlank(reqParams.path("userName").asText(null), threat.targetUser(), "ztaf-demo-user");

        return switch (event.getEventName()) {
            case "AttachUserPolicy" -> {
                String policyArn = reqParams.path("policyArn").asText("arn:aws:iam::aws:policy/AdministratorAccess");
                Map<String, String> params = new LinkedHashMap<>();
                params.put("userName", userName);
                params.put("policyArn", policyArn);
                yield new RemediationPlan(
                        "DETACH_MANAGED_POLICY",
                        params,
                        "Detach overly permissive managed policy '%s' from IAM user '%s' to restore least privilege."
                                .formatted(policyArn, userName)
                );
            }
            case "PutUserPolicy" -> {
                String policyName = reqParams.path("policyName").asText("emergency-wildcard-inline");
                Map<String, String> params = new LinkedHashMap<>();
                params.put("userName", userName);
                params.put("policyName", policyName);
                yield new RemediationPlan(
                        "DELETE_INLINE_POLICY",
                        params,
                        "Remove inline wildcard policy '%s' from IAM user '%s'.".formatted(policyName, userName)
                );
            }
            case "CreateAccessKey" -> new RemediationPlan(
                    "DEACTIVATE_ACCESS_KEY",
                    Map.of("userName", userName),
                    "Deactivate static IAM access keys on '%s' and require temporary STS federated sessions."
                            .formatted(userName)
            );
            case "AssumeRole" -> {
                if (userName.startsWith("ztaf-demo-") && !userName.contains("role")) {
                    yield new RemediationPlan(
                            "ATTACH_PERMISSION_BOUNDARY",
                            Map.of("userName", userName),
                            "Apply least-privilege permission boundary to contain anomalous session risk (%d/100)."
                                    .formatted(risk.riskScore())
                    );
                }
                yield new RemediationPlan(
                        "NO_ACTION",
                        Map.of("target", String.valueOf(event.getTargetArn())),
                        "Role session anomaly logged for continuous monitoring; no user-level mutation applicable."
                );
            }
            default -> new RemediationPlan(
                    "NO_ACTION",
                    Map.of(),
                    "No automated IAM remediation playbook mapped for event '" + event.getEventName() + "'."
            );
        };
    }

    private AgentReasoningStepEntity saveStep(
            Long findingId,
            String agentName,
            int stepOrder,
            String decision,
            String rationale,
            List<PolicyCitation> citations) {
        AgentReasoningStepEntity step = new AgentReasoningStepEntity();
        step.setFindingId(findingId);
        step.setAgentName(agentName);
        step.setStepOrder(stepOrder);
        step.setDecision(decision);
        step.setRationale(rationale);
        step.setCitations(toJson(citations));
        return stepRepository.save(step);
    }

    private AgentReasoningStepDto toStepDto(AgentReasoningStepEntity entity) {
        List<PolicyCitation> citations = List.of();
        if (entity.getCitations() != null && !entity.getCitations().isBlank()) {
            try {
                citations = objectMapper.readValue(entity.getCitations(), new TypeReference<>() {
                });
            } catch (Exception ignored) {
                citations = List.of();
            }
        }
        return new AgentReasoningStepDto(
                entity.getId(),
                entity.getAgentName(),
                entity.getStepOrder(),
                entity.getDecision(),
                entity.getRationale(),
                citations,
                entity.getCreatedAt()
        );
    }

    private String buildRagQuery(SecurityEventEntity event, ThreatAssessment threat, RiskVerdict risk) {
        return "%s %s %s AWS IAM Zero Trust policy %s"
                .formatted(event.getEventName(), threat.threatCategory(), risk.severity(), threat.summary());
    }

    private String buildFindingTitle(SecurityEventEntity event, ThreatAssessment threat) {
        return event.getEventName() + " — " + threat.threatCategory().replace('_', ' ');
    }

    private JsonNode extractDetail(String rawJson) {
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            return root.has("detail") && root.get("detail").isObject() ? root.get("detail") : root;
        } catch (Exception ex) {
            return objectMapper.createObjectNode();
        }
    }

    private String normalizeSeverity(String raw) {
        if (raw == null) return "MEDIUM";
        String upper = raw.trim().toUpperCase();
        return switch (upper) {
            case "CRITICAL", "HIGH", "MEDIUM", "LOW" -> upper;
            default -> "MEDIUM";
        };
    }

    private String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c;
            }
        }
        return "";
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
