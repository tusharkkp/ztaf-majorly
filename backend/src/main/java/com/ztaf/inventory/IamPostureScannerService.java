package com.ztaf.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ztaf.inventory.IamPostureModels.IamAccessKeyInfo;
import com.ztaf.inventory.IamPostureModels.IamPostureFinding;
import com.ztaf.inventory.IamPostureModels.IamPostureSnapshot;
import com.ztaf.inventory.IamPostureModels.IamRolePosture;
import com.ztaf.inventory.IamPostureModels.IamUserPosture;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.iam.IamClient;
import software.amazon.awssdk.services.iam.model.AccessKeyMetadata;
import software.amazon.awssdk.services.iam.model.AttachedPolicy;
import software.amazon.awssdk.services.iam.model.GetUserPolicyRequest;
import software.amazon.awssdk.services.iam.model.ListAccessKeysRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedRolePoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListAttachedUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListMfaDevicesRequest;
import software.amazon.awssdk.services.iam.model.ListRolesRequest;
import software.amazon.awssdk.services.iam.model.ListRolesResponse;
import software.amazon.awssdk.services.iam.model.ListUserPoliciesRequest;
import software.amazon.awssdk.services.iam.model.ListUsersRequest;
import software.amazon.awssdk.services.iam.model.ListUsersResponse;
import software.amazon.awssdk.services.iam.model.Role;
import software.amazon.awssdk.services.iam.model.StatusType;
import software.amazon.awssdk.services.iam.model.User;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Scans live AWS IAM identities, policies, MFA devices, and access keys
 * to detect Zero Trust violations and compute a baseline IAM Trust Score.
 */
@Service
public class IamPostureScannerService {

    private static final Set<String> HIGH_PRIVILEGE_POLICIES = Set.of(
            "AdministratorAccess",
            "IAMFullAccess",
            "PowerUserAccess"
    );
    private static final long MAX_ACCESS_KEY_AGE_DAYS = 90L;

    private final IamClient iamClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final String awsRegion;
    private final AtomicReference<IamPostureSnapshot> latestSnapshot = new AtomicReference<>();

    @Autowired
    public IamPostureScannerService(
            IamClient iamClient,
            ObjectMapper objectMapper,
            @Value("${ztaf.aws.region:us-east-1}") String awsRegion) {
        this(iamClient, objectMapper, Clock.systemUTC(), awsRegion);
    }

    IamPostureScannerService(IamClient iamClient, ObjectMapper objectMapper, Clock clock, String awsRegion) {
        this.iamClient = iamClient;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.awsRegion = awsRegion;
    }

    public IamPostureSnapshot getOrScanPosture() {
        IamPostureSnapshot cached = latestSnapshot.get();
        return cached != null ? cached : scanPosture();
    }

    public IamPostureSnapshot scanPosture() {
        Instant now = Instant.now(clock);
        List<IamPostureFinding> findings = new ArrayList<>();
        List<IamUserPosture> userPostures = scanUsers(now, findings);
        List<IamRolePosture> rolePostures = scanRoles(findings);

        int trustScore = computeTrustScore(findings);
        IamPostureSnapshot snapshot = new IamPostureSnapshot(
                now,
                awsRegion,
                userPostures.size(),
                rolePostures.size(),
                trustScore,
                List.copyOf(userPostures),
                List.copyOf(rolePostures),
                List.copyOf(findings)
        );
        latestSnapshot.set(snapshot);
        return snapshot;
    }

    private List<IamUserPosture> scanUsers(Instant now, List<IamPostureFinding> findings) {
        List<IamUserPosture> postures = new ArrayList<>();
        String marker = null;
        do {
            ListUsersRequest request = marker == null
                    ? ListUsersRequest.builder().build()
                    : ListUsersRequest.builder().marker(marker).build();
            ListUsersResponse response = iamClient.listUsers(request);

            for (User user : response.users()) {
                postures.add(evaluateUser(user, now, findings));
            }
            marker = Boolean.TRUE.equals(response.isTruncated()) ? response.marker() : null;
        } while (marker != null);
        return postures;
    }

    private IamUserPosture evaluateUser(User user, Instant now, List<IamPostureFinding> findings) {
        String userName = user.userName();
        String userArn = user.arn();
        List<String> riskFlags = new ArrayList<>();

        boolean mfaEnabled = !iamClient.listMFADevices(
                ListMfaDevicesRequest.builder().userName(userName).build()
        ).mfaDevices().isEmpty();

        if (!mfaEnabled) {
            riskFlags.add("NO_MFA");
            findings.add(new IamPostureFinding(
                    "IAM_USER",
                    userName,
                    userArn,
                    "MEDIUM",
                    "IAM user lacks MFA device",
                    "User '" + userName + "' does not have an active MFA device configured.",
                    "ENFORCE_MFA_OR_MIGRATE_TO_JIT_FEDERATION"
            ));
        }

        List<String> attachedPolicies = iamClient.listAttachedUserPolicies(
                ListAttachedUserPoliciesRequest.builder().userName(userName).build()
        ).attachedPolicies().stream().map(AttachedPolicy::policyName).toList();

        for (String policyName : attachedPolicies) {
            if (HIGH_PRIVILEGE_POLICIES.contains(policyName)) {
                String severity = "AdministratorAccess".equals(policyName) ? "CRITICAL" : "HIGH";
                riskFlags.add("HIGH_PRIVILEGE_POLICY:" + policyName);
                findings.add(new IamPostureFinding(
                        "IAM_USER",
                        userName,
                        userArn,
                        severity,
                        "Overly permissive managed policy attached: " + policyName,
                        "IAM user '" + userName + "' has '" + policyName + "' attached, violating least privilege.",
                        "DETACH_MANAGED_POLICY"
                ));
            }
        }

        List<String> inlinePolicies = iamClient.listUserPolicies(
                ListUserPoliciesRequest.builder().userName(userName).build()
        ).policyNames();

        for (String inlinePolicyName : inlinePolicies) {
            String rawDoc = iamClient.getUserPolicy(
                    GetUserPolicyRequest.builder().userName(userName).policyName(inlinePolicyName).build()
            ).policyDocument();
            if (containsWildcardPrivilege(rawDoc)) {
                riskFlags.add("WILDCARD_INLINE_POLICY:" + inlinePolicyName);
                findings.add(new IamPostureFinding(
                        "IAM_USER",
                        userName,
                        userArn,
                        "CRITICAL",
                        "Inline policy grants wildcard privileges: " + inlinePolicyName,
                        "Inline policy '" + inlinePolicyName + "' on user '" + userName + "' contains Allow * or iam:* statements.",
                        "DELETE_INLINE_POLICY"
                ));
            }
        }

        List<IamAccessKeyInfo> accessKeys = iamClient.listAccessKeys(
                ListAccessKeysRequest.builder().userName(userName).build()
        ).accessKeyMetadata().stream().map(meta -> toAccessKeyInfo(meta, now)).toList();

        long activeKeys = accessKeys.stream().filter(k -> "Active".equalsIgnoreCase(k.status())).count();
        if (activeKeys > 1) {
            riskFlags.add("MULTIPLE_ACTIVE_KEYS");
            findings.add(new IamPostureFinding(
                    "IAM_USER",
                    userName,
                    userArn,
                    "MEDIUM",
                    "Multiple active IAM access keys",
                    "User '" + userName + "' has " + activeKeys + " active long-lived access keys.",
                    "DEACTIVATE_ACCESS_KEY"
            ));
        }

        for (IamAccessKeyInfo key : accessKeys) {
            if ("Active".equalsIgnoreCase(key.status()) && key.ageDays() > MAX_ACCESS_KEY_AGE_DAYS) {
                riskFlags.add("STALE_ACCESS_KEY:" + key.accessKeyId());
                findings.add(new IamPostureFinding(
                        "IAM_ACCESS_KEY",
                        key.accessKeyId(),
                        userArn,
                        "HIGH",
                        "Active IAM access key exceeds 90-day rotation policy",
                        "Access key '" + key.accessKeyId() + "' for user '" + userName + "' is " + key.ageDays() + " days old.",
                        "DEACTIVATE_ACCESS_KEY"
                ));
            }
        }

        return new IamUserPosture(
                userName,
                userArn,
                user.createDate(),
                mfaEnabled,
                attachedPolicies,
                inlinePolicies,
                accessKeys,
                List.copyOf(riskFlags)
        );
    }

    private List<IamRolePosture> scanRoles(List<IamPostureFinding> findings) {
        List<IamRolePosture> postures = new ArrayList<>();
        String marker = null;
        do {
            ListRolesRequest request = marker == null
                    ? ListRolesRequest.builder().build()
                    : ListRolesRequest.builder().marker(marker).build();
            ListRolesResponse response = iamClient.listRoles(request);

            for (Role role : response.roles()) {
                if (role.path() != null && role.path().startsWith("/aws-service-role/")) {
                    continue;
                }
                postures.add(evaluateRole(role, findings));
            }
            marker = Boolean.TRUE.equals(response.isTruncated()) ? response.marker() : null;
        } while (marker != null);
        return postures;
    }

    private IamRolePosture evaluateRole(Role role, List<IamPostureFinding> findings) {
        String roleName = role.roleName();
        String roleArn = role.arn();
        List<String> riskFlags = new ArrayList<>();

        List<String> attachedPolicies = iamClient.listAttachedRolePolicies(
                ListAttachedRolePoliciesRequest.builder().roleName(roleName).build()
        ).attachedPolicies().stream().map(AttachedPolicy::policyName).toList();

        for (String policyName : attachedPolicies) {
            if ("AdministratorAccess".equals(policyName)) {
                riskFlags.add("ADMIN_ROLE_POLICY");
                findings.add(new IamPostureFinding(
                        "IAM_ROLE",
                        roleName,
                        roleArn,
                        "HIGH",
                        "Role has AdministratorAccess attached",
                        "IAM role '" + roleName + "' has AdministratorAccess attached instead of task-scoped least privilege.",
                        "DETACH_ROLE_POLICY"
                ));
            }
        }

        return new IamRolePosture(
                roleName,
                roleArn,
                attachedPolicies,
                List.of(),
                List.copyOf(riskFlags)
        );
    }

    private IamAccessKeyInfo toAccessKeyInfo(AccessKeyMetadata meta, Instant now) {
        String status = meta.status() != null ? meta.statusAsString() : StatusType.UNKNOWN_TO_SDK_VERSION.toString();
        long ageDays = meta.createDate() != null ? Math.max(0, ChronoUnit.DAYS.between(meta.createDate(), now)) : 0;
        return new IamAccessKeyInfo(meta.accessKeyId(), status, meta.createDate(), ageDays);
    }

    boolean containsWildcardPrivilege(String encodedPolicyDocument) {
        if (encodedPolicyDocument == null || encodedPolicyDocument.isBlank()) {
            return false;
        }
        try {
            String decoded = URLDecoder.decode(encodedPolicyDocument, StandardCharsets.UTF_8);
            JsonNode root = objectMapper.readTree(decoded);
            JsonNode statements = root.path("Statement");
            if (!statements.isArray()) {
                statements = objectMapper.createArrayNode().add(statements);
            }
            for (JsonNode stmt : statements) {
                if (!"Allow".equalsIgnoreCase(stmt.path("Effect").asText())) {
                    continue;
                }
                if (hasWildcardAction(stmt.path("Action"))) {
                    return true;
                }
            }
        } catch (Exception ignored) {
            return false;
        }
        return false;
    }

    private boolean hasWildcardAction(JsonNode actionNode) {
        if (actionNode.isTextual()) {
            return isWildcardActionString(actionNode.asText());
        }
        if (actionNode.isArray()) {
            for (JsonNode item : actionNode) {
                if (isWildcardActionString(item.asText())) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean isWildcardActionString(String action) {
        return "*".equals(action) || "*:*".equals(action) || "iam:*".equalsIgnoreCase(action);
    }

    private int computeTrustScore(List<IamPostureFinding> findings) {
        int score = 100;
        for (IamPostureFinding f : findings) {
            score -= switch (f.severity()) {
                case "CRITICAL" -> 25;
                case "HIGH" -> 15;
                case "MEDIUM" -> 8;
                default -> 3;
            };
        }
        return Math.max(0, score);
    }
}
