package com.ztaf.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.inventory.IamPostureModels.IamPostureSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.AccessKeyMetadata;
import software.amazon.awssdk.services.iam.model.AttachedPolicy;
import software.amazon.awssdk.services.iam.model.GetUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.GetUserPolicyResponse;
import software.amazon.awssdk.services.iam.model.ListAccessKeysRequest;
import software.amazon.awssdk.services.iam.model.ListAccessKeysResponse;
import software.amazon.awssdk.services.iam.model.ListAttachedRolePoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedRolePoliciesResponse;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesResponse;
import software.amazon.awssdk.services.iam.model.ListMfaDevicesRequest;
import software.amazon.awssdk.services.iam.model.ListMfaDevicesResponse;
import software.amazon.awssdk.services.iam.model.ListRolesRequest;
import software.amazon.awssdk.services.iam.model.ListRolesResponse;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesResponse;
import software.amazon.awssdk.services.iam.model.ListUsersRequest;
import software.amazon.awssdk.services.iam.model.ListUsersResponse;
import software.amazon.awssdk.services.iam.model.MFADevice;
import software.amazon.awssdk.services.iam.model.Role;
import software.amazon.awssdk.services.iam.model.StatusType;
import software.amazon.awssdk.services.iam.model.User;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IamPostureScannerServiceTest {

    @Mock
    private IamClient iamClient;

    private IamPostureScannerService scannerService;
    private final Instant fixedNow = Instant.parse("2026-12-17T00:00:00Z");

    @BeforeEach
    void setUp() {
        scannerService = new IamPostureScannerService(
                iamClient,
                new ObjectMapper(),
                Clock.fixed(fixedNow, ZoneOffset.UTC),
                "us-east-1"
        );
    }

    @Test
    void detectsAdminPolicyNoMfaWildcardInlineAndStaleKey() {
        User demoUser = User.builder()
                .userName("ztaf-demo-user")
                .arn("arn:aws:iam::123456789012:user/ztaf-demo-user")
                .createDate(fixedNow.minus(10, ChronoUnit.DAYS))
                .build();

        when(iamClient.listUsers(any(ListUsersRequest.class))).thenReturn(
                ListUsersResponse.builder().users(demoUser).isTruncated(false).build()
        );
        when(iamClient.listMFADevices(any(ListMfaDevicesRequest.class))).thenReturn(
                ListMfaDevicesResponse.builder().build()
        );
        when(iamClient.listAttachedUserPolicies(any(ListAttachedUserPoliciesRequest.class))).thenReturn(
                ListAttachedUserPoliciesResponse.builder()
                        .attachedPolicies(AttachedPolicy.builder().policyName("AdministratorAccess").build())
                        .build()
        );
        when(iamClient.listUserPolicies(any(ListUserPoliciesRequest.class))).thenReturn(
                ListUserPoliciesResponse.builder().policyNames("inline-wildcard").build()
        );

        String policyJson = "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":\"*\",\"Resource\":\"*\"}]}";
        when(iamClient.getUserPolicy(any(GetUserPolicyRequest.class))).thenReturn(
                GetUserPolicyResponse.builder()
                        .policyDocument(URLEncoder.encode(policyJson, StandardCharsets.UTF_8))
                        .build()
        );
        when(iamClient.listAccessKeys(any(ListAccessKeysRequest.class))).thenReturn(
                ListAccessKeysResponse.builder()
                        .accessKeyMetadata(AccessKeyMetadata.builder()
                                .accessKeyId("AKIAEXAMPLE123")
                                .status(StatusType.ACTIVE)
                                .createDate(fixedNow.minus(120, ChronoUnit.DAYS))
                                .build())
                        .build()
        );
        when(iamClient.listRoles(any(ListRolesRequest.class))).thenReturn(
                ListRolesResponse.builder().isTruncated(false).build()
        );

        IamPostureSnapshot snapshot = scannerService.scanPosture();

        assertThat(snapshot.totalUsers()).isEqualTo(1);
        assertThat(snapshot.findings()).hasSize(4);
        assertThat(snapshot.findings())
                .extracting(IamPostureModels.IamPostureFinding::recommendedPlaybook)
                .containsExactlyInAnyOrder(
                        "ENFORCE_MFA_OR_MIGRATE_TO_JIT_FEDERATION",
                        "DETACH_MANAGED_POLICY",
                        "DELETE_INLINE_POLICY",
                        "DEACTIVATE_ACCESS_KEY"
                );
        // 100 - 8 (MEDIUM no MFA) - 25 (CRITICAL admin) - 25 (CRITICAL wildcard) - 15 (HIGH stale key) = 27
        assertThat(snapshot.trustScore()).isEqualTo(27);
    }

    @Test
    void returnsPerfectTrustScoreForCompliantUserAndRole() {
        User compliantUser = User.builder()
                .userName("compliant-user")
                .arn("arn:aws:iam::123456789012:user/compliant-user")
                .createDate(fixedNow.minus(5, ChronoUnit.DAYS))
                .build();
        Role readonlyRole = Role.builder()
                .roleName("ztaf-demo-readonly-role")
                .arn("arn:aws:iam::123456789012:role/ztaf-demo-readonly-role")
                .path("/")
                .build();

        when(iamClient.listUsers(any(ListUsersRequest.class))).thenReturn(
                ListUsersResponse.builder().users(compliantUser).isTruncated(false).build()
        );
        when(iamClient.listMFADevices(any(ListMfaDevicesRequest.class))).thenReturn(
                ListMfaDevicesResponse.builder()
                        .mfaDevices(MFADevice.builder().serialNumber("arn:aws:iam::123456789012:mfa/u").build())
                        .build()
        );
        when(iamClient.listAttachedUserPolicies(any(ListAttachedUserPoliciesRequest.class))).thenReturn(
                ListAttachedUserPoliciesResponse.builder().build()
        );
        when(iamClient.listUserPolicies(any(ListUserPoliciesRequest.class))).thenReturn(
                ListUserPoliciesResponse.builder().build()
        );
        when(iamClient.listAccessKeys(any(ListAccessKeysRequest.class))).thenReturn(
                ListAccessKeysResponse.builder().build()
        );
        when(iamClient.listRoles(any(ListRolesRequest.class))).thenReturn(
                ListRolesResponse.builder().roles(readonlyRole).isTruncated(false).build()
        );
        when(iamClient.listAttachedRolePolicies(any(ListAttachedRolePoliciesRequest.class))).thenReturn(
                ListAttachedRolePoliciesResponse.builder()
                        .attachedPolicies(AttachedPolicy.builder().policyName("ReadOnlyAccess").build())
                        .build()
        );

        IamPostureSnapshot snapshot = scannerService.scanPosture();

        assertThat(snapshot.totalUsers()).isEqualTo(1);
        assertThat(snapshot.totalRoles()).isEqualTo(1);
        assertThat(snapshot.findings()).isEmpty();
        assertThat(snapshot.trustScore()).isEqualTo(100);
    }
}
