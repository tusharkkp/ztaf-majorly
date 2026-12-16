# NIST SP 800-207: Zero Trust Architecture Principles for Cloud IAM

## Tenet 1 & 2: All Data Sources and Computing Services Are Resources; All Communication Is Secured
Under NIST SP 800-207, every cloud API endpoint, IAM role, and administrative console session is a protected resource regardless of network location. Implicit trust based on corporate IP ranges or prior authentication is eliminated.

## Tenet 3: Access to Individual Enterprise Resources Is Granted on a Per-Session Basis
Trust in the requester is evaluated before access is granted, and permissions are scoped strictly to the immediate task. Long-lived standing console passwords and static administrator access keys violate per-session access; Just-In-Time (JIT) temporary AWS STS credentials (`AssumeRole` with short TTL and inline session policies) enforce per-session Zero Trust.

## Tenet 4: Access to Resources Is Determined by Dynamic Policy
Access decisions must incorporate identity attributes, observable behavioral state, device/source context (IP, user-agent, anomaly signals), and resource sensitivity. Static wildcard policies (`AdministratorAccess`, `Action: "*"`) bypass dynamic policy evaluation and must be flagged and remediated.

## Tenet 5: Continuous Monitoring and Risk Re-Evaluation
No asset or identity is trusted indefinitely. Real-time telemetry (AWS CloudTrail IAM and STS events) and periodic IAM posture scans continuously measure the security posture of users, roles, and active keys, triggering adaptive re-evaluation or revocation when risk increases.

## Tenet 6 & 7: Strict Authentication & Continuous Improvement
Authentication and authorization are dynamic and strictly enforced before access is allowed (via MFA and short-lived federated sessions). Telemetry from every access request and policy decision feeds back into organizational Zero Trust policies for continuous hardening.
