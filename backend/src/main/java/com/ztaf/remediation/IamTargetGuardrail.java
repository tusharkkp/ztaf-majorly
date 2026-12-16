package com.ztaf.remediation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Enforces safety boundaries so mutating IAM playbooks only touch designated demo identities.
 */
@Component
public class IamTargetGuardrail {

    private final String allowedPrefix;

    public IamTargetGuardrail(
            @Value("${ztaf.aws.allowed-jit-role-prefix:ztaf-demo-}") String allowedPrefix) {
        this.allowedPrefix = allowedPrefix == null ? "" : allowedPrefix.trim();
    }

    public void verifyTargetAllowed(String identityName) {
        if (identityName == null || identityName.isBlank()) {
            throw new IllegalArgumentException("Target IAM identity name is required for remediation");
        }
        if (!allowedPrefix.isBlank() && !identityName.trim().startsWith(allowedPrefix)) {
            throw new IllegalArgumentException(
                    "Remediation guardrail blocked action on '" + identityName
                            + "': only identities prefixed with '" + allowedPrefix + "' may be modified"
            );
        }
    }
}
