package com.ztaf.inventory;

import java.time.Instant;
import java.util.List;

/**
 * Immutable DTOs representing an AWS IAM Zero Trust posture snapshot.
 */
public final class IamPostureModels {

    private IamPostureModels() {
    }

    public record IamAccessKeyInfo(
            String accessKeyId,
            String status,
            Instant createDate,
            long ageDays
    ) {
    }

    public record IamUserPosture(
            String userName,
            String arn,
            Instant createDate,
            boolean mfaEnabled,
            List<String> attachedPolicies,
            List<String> inlinePolicies,
            List<IamAccessKeyInfo> accessKeys,
            List<String> riskFlags
    ) {
    }

    public record IamRolePosture(
            String roleName,
            String arn,
            List<String> attachedPolicies,
            List<String> inlinePolicies,
            List<String> riskFlags
    ) {
    }

    public record IamPostureFinding(
            String resourceType,
            String resourceName,
            String resourceArn,
            String severity,
            String title,
            String description,
            String recommendedPlaybook
    ) {
    }

    public record IamPostureSnapshot(
            Instant scannedAt,
            String awsRegion,
            int totalUsers,
            int totalRoles,
            int trustScore,
            List<IamUserPosture> users,
            List<IamRolePosture> roles,
            List<IamPostureFinding> findings
    ) {
    }
}
