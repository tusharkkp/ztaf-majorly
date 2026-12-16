package com.ztaf.federation;

import org.springframework.stereotype.Component;

/**
 * Builds deterministic, least-privilege inline STS session policies for JIT access presets.
 */
@Component
public class SessionPolicyFactory {

    private static final String IAM_READ_ONLY_POLICY = """
            {"Version":"2012-10-17","Statement":[{"Sid":"ZtafJitIamReadOnly","Effect":"Allow","Action":["iam:Get*","iam:List*","sts:GetCallerIdentity"],"Resource":"*"}]}""";

    private static final String SECURITY_AUDIT_POLICY = """
            {"Version":"2012-10-17","Statement":[{"Sid":"ZtafJitSecurityAudit","Effect":"Allow","Action":["iam:Get*","iam:List*","iam:GenerateCredentialReport","cloudtrail:LookupEvents","sts:GetCallerIdentity"],"Resource":"*"}]}""";

    public String buildPolicyJson(String scopePreset) {
        if (scopePreset == null) {
            throw new IllegalArgumentException("scopePreset is required");
        }
        return switch (scopePreset.trim().toUpperCase()) {
            case "IAM_READ_ONLY" -> IAM_READ_ONLY_POLICY;
            case "SECURITY_AUDIT" -> SECURITY_AUDIT_POLICY;
            default -> throw new IllegalArgumentException(
                    "Unsupported scopePreset: " + scopePreset + " (expected IAM_READ_ONLY or SECURITY_AUDIT)"
            );
        };
    }
}
