package com.ztaf.telemetry;

import com.ztaf.domain.SecurityEventEntity;

/**
 * Spring application event published whenever an IAM/STS telemetry event is persisted.
 */
public record TelemetryIngestedEvent(SecurityEventEntity securityEvent) {
}
