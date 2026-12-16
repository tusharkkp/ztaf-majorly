package com.ztaf.remediation;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.AccessKeyMetadata;
import software.amazon.awssdk.services.iam.model.AttachedPolicy;
import software.amazon.awssdk.services.iam.model.DeleteUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.DetachUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.GetUserRequest;
import software.amazon.awssdk.services.iam.model.ListAccessKeysRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.PutUserPermissionsBoundaryRequest;
import software.amazon.awssdk.services.iam.model.StatusType;
import software.amazon.awssdk.services.iam.model.UpdateAccessKeyRequest;
import software.amazon.awssdk.services.iam.model.User;

import java.util.List;
import java.util.Map;

/**
 * Executes strictly allow-listed, deterministic AWS IAM remediation playbooks
 * with pre-execution state capture and post-execution verification.
 */
@Component
public class IamPlaybookExecutor {

    public record ExecutionResult(String beforeStateJson, String afterStateJson) {
    }

    private final IamClient iamClient;
    private final IamTargetGuardrail targetGuardrail;
    private final ObjectMapper objectMapper;
    private final String defaultBoundaryArn;

    public IamPlaybookExecutor(
            IamClient iamClient,
            IamTargetGuardrail targetGuardrail,
            ObjectMapper objectMapper,
            @Value("${ztaf.aws.least-privilege-boundary-arn:}") String defaultBoundaryArn) {
        this.iamClient = iamClient;
        this.targetGuardrail = targetGuardrail;
        this.objectMapper = objectMapper;
        this.defaultBoundaryArn = defaultBoundaryArn == null ? "" : defaultBoundaryArn.trim();
    }

    public ExecutionResult execute(String playbookName, String parametersJson) {
        JsonNode params = parseParams(parametersJson);
        String userName = params.path("userName").asText("");
        targetGuardrail.verifyTargetAllowed(userName);

        return switch (playbookName) {
            case "DETACH_MANAGED_POLICY" -> detachManagedPolicy(userName, params);
            case "DELETE_INLINE_POLICY" -> deleteInlinePolicy(userName, params);
            case "DEACTIVATE_ACCESS_KEY" -> deactivateAccessKey(userName, params);
            case "ATTACH_PERMISSION_BOUNDARY" -> attachPermissionBoundary(userName, params);
            default -> throw new IllegalArgumentException("Playbook is not allow-listed: " + playbookName);
        };
    }

    private ExecutionResult detachManagedPolicy(String userName, JsonNode params) {
        String policyArn = params.path("policyArn").asText("arn:aws:iam::aws:policy/AdministratorAccess");
        List<String> before = listAttachedPolicyArns(userName);

        iamClient.detachUserPolicy(DetachUserPolicyRequest.builder()
                .userName(userName)
                .policyArn(policyArn)
                .build());

        List<String> after = listAttachedPolicyArns(userName);
        return new ExecutionResult(
                toJson(Map.of("userName", userName, "attachedPolicyArns", before)),
                toJson(Map.of("userName", userName, "detachedPolicyArn", policyArn, "attachedPolicyArns", after))
        );
    }

    private ExecutionResult deleteInlinePolicy(String userName, JsonNode params) {
        String policyName = params.path("policyName").asText("emergency-wildcard-inline");
        List<String> before = listInlinePolicies(userName);

        iamClient.deleteUserPolicy(DeleteUserPolicyRequest.builder()
                .userName(userName)
                .policyName(policyName)
                .build());

        List<String> after = listInlinePolicies(userName);
        return new ExecutionResult(
                toJson(Map.of("userName", userName, "inlinePolicyNames", before)),
                toJson(Map.of("userName", userName, "deletedPolicyName", policyName, "inlinePolicyNames", after))
        );
    }

    private ExecutionResult deactivateAccessKey(String userName, JsonNode params) {
        String requestedKeyId = params.path("accessKeyId").asText("");
        List<AccessKeyMetadata> beforeKeys = iamClient.listAccessKeys(
                ListAccessKeysRequest.builder().userName(userName).build()
        ).accessKeyMetadata();

        List<String> keysToDisable = requestedKeyId.isBlank()
                ? beforeKeys.stream()
                        .filter(k -> k.status() == StatusType.ACTIVE)
                        .map(AccessKeyMetadata::accessKeyId)
                        .toList()
                : List.of(requestedKeyId);

        for (String keyId : keysToDisable) {
            iamClient.updateAccessKey(UpdateAccessKeyRequest.builder()
                    .userName(userName)
                    .accessKeyId(keyId)
                    .status(StatusType.INACTIVE)
                    .build());
        }

        List<AccessKeyMetadata> afterKeys = iamClient.listAccessKeys(
                ListAccessKeysRequest.builder().userName(userName).build()
        ).accessKeyMetadata();

        return new ExecutionResult(
                toJson(Map.of("userName", userName, "keys", summarizeKeys(beforeKeys))),
                toJson(Map.of("userName", userName, "deactivatedKeys", keysToDisable, "keys", summarizeKeys(afterKeys)))
        );
    }

    private ExecutionResult attachPermissionBoundary(String userName, JsonNode params) {
        String boundaryArn = params.path("boundaryArn").asText(defaultBoundaryArn);
        if (boundaryArn == null || boundaryArn.isBlank()) {
            throw new IllegalArgumentException("boundaryArn parameter or ZTAF_LEAST_PRIVILEGE_BOUNDARY_ARN is required");
        }

        String beforeBoundary = getUserBoundaryArn(userName);
        iamClient.putUserPermissionsBoundary(PutUserPermissionsBoundaryRequest.builder()
                .userName(userName)
                .permissionsBoundary(boundaryArn)
                .build());
        String afterBoundary = getUserBoundaryArn(userName);

        return new ExecutionResult(
                toJson(Map.of("userName", userName, "permissionsBoundaryArn", beforeBoundary)),
                toJson(Map.of("userName", userName, "permissionsBoundaryArn", afterBoundary))
        );
    }

    private List<String> listAttachedPolicyArns(String userName) {
        return iamClient.listAttachedUserPolicies(
                ListAttachedUserPoliciesRequest.builder().userName(userName).build()
        ).attachedPolicies().stream().map(AttachedPolicy::policyArn).toList();
    }

    private List<String> listInlinePolicies(String userName) {
        return iamClient.listUserPolicies(
                ListUserPoliciesRequest.builder().userName(userName).build()
        ).policyNames();
    }

    private String getUserBoundaryArn(String userName) {
        User user = iamClient.getUser(GetUserRequest.builder().userName(userName).build()).user();
        return user.permissionsBoundary() != null ? user.permissionsBoundary().permissionsBoundaryArn() : "none";
    }

    private List<Map<String, String>> summarizeKeys(List<AccessKeyMetadata> keys) {
        return keys.stream()
                .map(k -> Map.of(
                        "accessKeyId", k.accessKeyId(),
                        "status", k.statusAsString()
                ))
                .toList();
    }

    private JsonNode parseParams(String parametersJson) {
        try {
            return objectMapper.readTree(parametersJson == null || parametersJson.isBlank() ? "{}" : parametersJson);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid remediation parameters JSON", ex);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }
}
