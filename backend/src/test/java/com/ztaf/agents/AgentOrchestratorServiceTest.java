package com.ztaf.agents;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.agents.AgentModels.ComplianceVerdict;
import com.ztaf.agents.AgentModels.IncidentDetailDto;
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
import com.ztaf.rag.RagSearchService.SearchResult;
import com.ztaf.remediation.GuardrailPolicyService;
import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import com.ztaf.remediation.RemediationService;
import com.ztaf.telemetry.TelemetryStreamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentOrchestratorServiceTest {

    @Mock
    private GeminiLlmClient geminiClient;
    @Mock
    private RagSearchService ragSearchService;
    @Mock
    private IncidentFindingRepository findingRepository;
    @Mock
    private AgentReasoningStepRepository stepRepository;
    @Mock
    private RemediationActionRepository actionRepository;
    @Mock
    private SecurityEventRepository eventRepository;
    @Mock
    private GuardrailPolicyService guardrailPolicyService;
    @Mock
    private RemediationService remediationService;
    @Mock
    private TelemetryStreamService streamService;

    private AgentOrchestratorService orchestrator;

    @BeforeEach
    void setUp() {
        orchestrator = new AgentOrchestratorService(
                geminiClient,
                ragSearchService,
                findingRepository,
                stepRepository,
                actionRepository,
                eventRepository,
                guardrailPolicyService,
                remediationService,
                streamService,
                new ObjectMapper()
        );

        AtomicLong ids = new AtomicLong(1);
        when(findingRepository.save(any(IncidentFindingEntity.class))).thenAnswer(inv -> {
            IncidentFindingEntity e = inv.getArgument(0);
            if (e.getId() == null) e.setId(100L);
            if (e.getCreatedAt() == null) e.setCreatedAt(Instant.now());
            return e;
        });
        when(findingRepository.findById(100L)).thenAnswer(inv -> {
            IncidentFindingEntity e = new IncidentFindingEntity();
            e.setId(100L);
            e.setEventId(1L);
            e.setTitle("Finding");
            e.setSeverity("CRITICAL");
            e.setRiskScore(92);
            e.setStatus("OPEN");
            e.setSummary("Summary");
            e.setCreatedAt(Instant.now());
            return Optional.of(e);
        });
        when(stepRepository.save(any(AgentReasoningStepEntity.class))).thenAnswer(inv -> {
            AgentReasoningStepEntity s = inv.getArgument(0);
            s.setId(ids.getAndIncrement());
            s.setCreatedAt(Instant.now());
            return s;
        });
        when(actionRepository.save(any(RemediationActionEntity.class))).thenAnswer(inv -> {
            RemediationActionEntity a = inv.getArgument(0);
            if (a.getId() == null) a.setId(50L);
            a.setCreatedAt(Instant.now());
            return a;
        });
    }

    @Test
    void runsFourAgentStagesWithFallbackAndQueuesHitlRemediation() {
        SecurityEventEntity event = buildEvent(
                "AttachUserPolicy",
                """
                {"detail":{"eventName":"AttachUserPolicy","requestParameters":{"userName":"ztaf-demo-user","policyArn":"arn:aws:iam::aws:policy/AdministratorAccess"}}}
                """
        );

        when(geminiClient.isConfigured()).thenReturn(false);
        when(ragSearchService.retrieve(anyString(), anyInt())).thenReturn(new SearchResult(
                "PGVECTOR_COSINE",
                List.of(new PolicyCitation(
                        1L, "org-policies/org-iam-zero-trust-policy.md", "Organizational Policy",
                        "ORG-IAM-01", "No IAM user may hold AdministratorAccess permanently.", 0.95
                ))
        ));
        when(guardrailPolicyService.getActivePolicy())
                .thenReturn(new GuardrailPolicyDto("HITL_APPROVAL", 75, "system", Instant.now()));

        IncidentDetailDto detail = orchestrator.analyzeEvent(event);

        assertThat(detail.reasoningSteps()).hasSize(4);
        assertThat(detail.reasoningSteps().get(2).citations()).hasSize(1);
        assertThat(detail.remediations()).hasSize(1);
        assertThat(detail.remediations().getFirst().playbookName()).isEqualTo("DETACH_MANAGED_POLICY");
        assertThat(detail.remediations().getFirst().status()).isEqualTo("PENDING_APPROVAL");
        verify(streamService).publishEvent(eq("incident-created"), any());
    }

    @Test
    void autoRemediatesWhenModeIsAutoAndRiskWithinCapUsingGemini() {
        SecurityEventEntity event = buildEvent(
                "CreateAccessKey",
                """
                {"detail":{"eventName":"CreateAccessKey","requestParameters":{"userName":"ztaf-demo-user"}}}
                """
        );

        when(geminiClient.isConfigured()).thenReturn(true);
        when(geminiClient.generateStructuredJson(anyString(), anyString(), any(), eq(ThreatAssessment.class)))
                .thenReturn(new ThreatAssessment(true, "STANDING_KEY", "ztaf-demo-user", "Created static key"));
        when(geminiClient.generateStructuredJson(anyString(), anyString(), any(), eq(RiskVerdict.class)))
                .thenReturn(new RiskVerdict(70, "HIGH", "KEY_EXPOSURE", "Static keys lack expiration"));
        when(ragSearchService.retrieve(anyString(), anyInt())).thenReturn(new SearchResult(
                "PGVECTOR_COSINE",
                List.of(new PolicyCitation(
                        2L, "aws-iam-best-practices/iam-least-privilege-and-sts.md", "AWS IAM Best Practices",
                        "Prefer Temporary Credentials", "Use STS instead of long-lived keys.", 0.91
                ))
        ));
        when(geminiClient.generateStructuredJson(anyString(), anyString(), any(), eq(ComplianceVerdict.class)))
                .thenReturn(new ComplianceVerdict(List.of("ORG-IAM-03"), "Violates [AWS IAM Best Practices]."));
        when(guardrailPolicyService.getActivePolicy())
                .thenReturn(new GuardrailPolicyDto("AUTO_REMEDIATE", 75, "admin", Instant.now()));
        when(remediationService.executeAction(any(), eq("auto-remediate-agent")))
                .thenReturn(new RemediationActionDto(
                        50L, 100L, "DEACTIVATE_ACCESS_KEY", "{\"userName\":\"ztaf-demo-user\"}",
                        "AUTO_REMEDIATE", "EXECUTED", "{}", "{}", "auto-remediate-agent",
                        null, Instant.now(), Instant.now()
                ));

        IncidentDetailDto detail = orchestrator.analyzeEvent(event);

        assertThat(detail.remediations()).hasSize(1);
        assertThat(detail.remediations().getFirst().status()).isEqualTo("EXECUTED");
        verify(remediationService).executeAction(any(), eq("auto-remediate-agent"));
    }

    private SecurityEventEntity buildEvent(String eventName, String rawPayload) {
        SecurityEventEntity event = new SecurityEventEntity();
        event.setId(1L);
        event.setEventSource("iam.amazonaws.com");
        event.setEventName(eventName);
        event.setActorArn("arn:aws:iam::123456789012:user/dev-operator");
        event.setTargetArn("ztaf-demo-user");
        event.setSourceIp("198.51.100.42");
        event.setRawPayload(rawPayload);
        event.setReceivedAt(Instant.now());
        return event;
    }
}
