package com.ztaf.remediation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.remediation.IamPlaybookExecutor.ExecutionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.AccessKeyMetadata;
import software.amazon.awssdk.services.iam.model.AttachedPolicy;
import software.amazon.awssdk.services.iam.model.DeleteUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.DetachUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.ListAccessKeysRequest;
import software.amazon.awssdk.services.iam.model.ListAccessKeysResponse;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesResponse;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesResponse;
import software.amazon.awssdk.services.iam.model.StatusType;
import software.amazon.awssdk.services.iam.model.UpdateAccessKeyRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IamPlaybookExecutorTest {

    @Mock
    private IamClient iamClient;

    private IamPlaybookExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new IamPlaybookExecutor(
                iamClient,
                new IamTargetGuardrail("ztaf-demo-"),
                new ObjectMapper(),
                "arn:aws:iam::123456789012:policy/ztaf-demo-least-privilege-boundary"
        );
    }

    @Test
    void blocksMutationOutsideDemoPrefixGuardrail() {
        assertThatThrownBy(() -> executor.execute(
                "DETACH_MANAGED_POLICY",
                "{\"userName\":\"prod-admin-user\",\"policyArn\":\"arn:aws:iam::aws:policy/AdministratorAccess\"}"
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ztaf-demo-");

        verify(iamClient, never()).detachUserPolicy(any(DetachUserPolicyRequest.class));
    }

    @Test
    void detachesManagedPolicyAndCapturesBeforeAfterState() {
        when(iamClient.listAttachedUserPolicies(any(ListAttachedUserPoliciesRequest.class)))
                .thenReturn(ListAttachedUserPoliciesResponse.builder()
                        .attachedPolicies(AttachedPolicy.builder()
                                .policyArn("arn:aws:iam::aws:policy/AdministratorAccess")
                                .build())
                        .build())
                .thenReturn(ListAttachedUserPoliciesResponse.builder().build());

        ExecutionResult result = executor.execute(
                "DETACH_MANAGED_POLICY",
                "{\"userName\":\"ztaf-demo-user\",\"policyArn\":\"arn:aws:iam::aws:policy/AdministratorAccess\"}"
        );

        verify(iamClient).detachUserPolicy(any(DetachUserPolicyRequest.class));
        assertThat(result.beforeStateJson()).contains("AdministratorAccess");
        assertThat(result.afterStateJson()).contains("\"attachedPolicyArns\":[]");
    }

    @Test
    void deletesInlinePolicyAndDeactivatesActiveKey() {
        when(iamClient.listUserPolicies(any(ListUserPoliciesRequest.class)))
                .thenReturn(ListUserPoliciesResponse.builder().policyNames("emergency-wildcard-inline").build())
                .thenReturn(ListUserPoliciesResponse.builder().build());

        ExecutionResult inlineRes = executor.execute(
                "DELETE_INLINE_POLICY",
                "{\"userName\":\"ztaf-demo-user\",\"policyName\":\"emergency-wildcard-inline\"}"
        );
        verify(iamClient).deleteUserPolicy(any(DeleteUserPolicyRequest.class));
        assertThat(inlineRes.beforeStateJson()).contains("emergency-wildcard-inline");
        assertThat(inlineRes.afterStateJson()).contains("\"inlinePolicyNames\":[]");

        when(iamClient.listAccessKeys(any(ListAccessKeysRequest.class)))
                .thenReturn(ListAccessKeysResponse.builder()
                        .accessKeyMetadata(AccessKeyMetadata.builder()
                                .accessKeyId("AKIA123")
                                .status(StatusType.ACTIVE)
                                .build())
                        .build())
                .thenReturn(ListAccessKeysResponse.builder()
                        .accessKeyMetadata(AccessKeyMetadata.builder()
                                .accessKeyId("AKIA123")
                                .status(StatusType.INACTIVE)
                                .build())
                        .build());

        ExecutionResult keyRes = executor.execute(
                "DEACTIVATE_ACCESS_KEY",
                "{\"userName\":\"ztaf-demo-user\"}"
        );
        verify(iamClient).updateAccessKey(any(UpdateAccessKeyRequest.class));
        assertThat(keyRes.afterStateJson()).contains("AKIA123");
        assertThat(keyRes.afterStateJson()).contains("Inactive");
    }
}
