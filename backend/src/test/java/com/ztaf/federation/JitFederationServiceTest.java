package com.ztaf.federation;

import com.ztaf.domain.FederatedSessionEntity;
import com.ztaf.domain.FederatedSessionRepository;
import com.ztaf.federation.FederationModels.FederatedSessionDto;
import com.ztaf.federation.FederationModels.FederatedSessionIssueResponse;
import com.ztaf.federation.FederationModels.JitAccessRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.sts.StsClient;
import software.amazon.awssdk.services.sts.model.AssumeRoleRequest;
import software.amazon.awssdk.services.sts.model.AssumeRoleResponse;
import software.amazon.awssdk.services.sts.model.Credentials;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JitFederationServiceTest {

    @Mock
    private FederatedSessionRepository repository;

    @Mock
    private StsClient stsClient;

    @Mock
    private AwsFederationUrlBuilder urlBuilder;

    private JitFederationService service;
    private final Instant fixedNow = Instant.parse("2026-12-17T00:00:00Z");

    @BeforeEach
    void setUp() {
        service = new JitFederationService(
                repository,
                stsClient,
                new SessionPolicyFactory(),
                urlBuilder,
                Clock.fixed(fixedNow, ZoneOffset.UTC),
                "ztaf-demo-"
        );
    }

    @Test
    void rejectsRoleArnOutsideAllowedPrefixGuardrail() {
        JitAccessRequest request = new JitAccessRequest(
                "dev-alice",
                "arn:aws:iam::123456789012:role/production-admin-role",
                900,
                "IAM_READ_ONLY",
                "Investigating"
        );

        assertThatThrownBy(() -> service.requestAccess(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ztaf-demo-");
    }

    @Test
    void requestCreatesPendingHitlSessionAndApprovalIssuesFederatedUrl() {
        JitAccessRequest request = new JitAccessRequest(
                "dev-alice",
                "arn:aws:iam::123456789012:role/ztaf-demo-readonly-role",
                900,
                "IAM_READ_ONLY",
                "Audit IAM keys"
        );

        when(repository.save(any(FederatedSessionEntity.class))).thenAnswer(inv -> {
            FederatedSessionEntity entity = inv.getArgument(0);
            if (entity.getId() == null) {
                entity.setId(42L);
                entity.setCreatedAt(fixedNow);
            }
            return entity;
        });

        FederatedSessionDto pending = service.requestAccess(request);
        assertThat(pending.status()).isEqualTo("PENDING_APPROVAL");
        assertThat(pending.riskScore()).isEqualTo(15);

        FederatedSessionEntity stored = new FederatedSessionEntity();
        stored.setId(42L);
        stored.setRequester("dev-alice");
        stored.setRoleArn(request.roleArn());
        stored.setDurationSec(900);
        stored.setRiskScore(15);
        stored.setStatus("PENDING_APPROVAL");
        stored.setSessionName("ztaf-dev-alice-123");
        stored.setScopedPolicy(new SessionPolicyFactory().buildPolicyJson("IAM_READ_ONLY"));
        stored.setCreatedAt(fixedNow);

        when(repository.findById(42L)).thenReturn(Optional.of(stored));

        Credentials creds = Credentials.builder()
                .accessKeyId("ASIA123")
                .secretAccessKey("sec")
                .sessionToken("tok")
                .expiration(fixedNow.plusSeconds(900))
                .build();
        when(stsClient.assumeRole(any(AssumeRoleRequest.class)))
                .thenReturn(AssumeRoleResponse.builder().credentials(creds).build());
        when(urlBuilder.buildConsoleUrl(eq(creds), eq(900)))
                .thenReturn("https://signin.aws.amazon.com/federation?Action=login&SigninToken=xyz");

        FederatedSessionIssueResponse issued = service.approveSession(42L, "sec-lead");

        ArgumentCaptor<AssumeRoleRequest> captor = ArgumentCaptor.forClass(AssumeRoleRequest.class);
        verify(stsClient).assumeRole(captor.capture());
        assertThat(captor.getValue().roleArn()).isEqualTo(request.roleArn());
        assertThat(captor.getValue().durationSeconds()).isEqualTo(900);
        assertThat(captor.getValue().policy()).contains("ZtafJitIamReadOnly");

        assertThat(issued.session().status()).isEqualTo("ACTIVE");
        assertThat(issued.session().approvedBy()).isEqualTo("sec-lead");
        assertThat(issued.session().expiresAt()).isEqualTo(fixedNow.plusSeconds(900));
        assertThat(issued.federatedUrl()).contains("SigninToken=xyz");
    }

    @Test
    void rejectTransitionsPendingSessionToRejected() {
        FederatedSessionEntity stored = new FederatedSessionEntity();
        stored.setId(7L);
        stored.setRequester("dev-alice");
        stored.setRoleArn("arn:aws:iam::123456789012:role/ztaf-demo-readonly-role");
        stored.setDurationSec(900);
        stored.setRiskScore(15);
        stored.setStatus("PENDING_APPROVAL");
        stored.setCreatedAt(fixedNow);

        when(repository.findById(7L)).thenReturn(Optional.of(stored));
        when(repository.save(any(FederatedSessionEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        FederatedSessionDto rejected = service.rejectSession(7L, "sec-lead", "No ticket linked");
        assertThat(rejected.status()).isEqualTo("REJECTED");
        assertThat(rejected.rejectedReason()).isEqualTo("No ticket linked");
    }
}
