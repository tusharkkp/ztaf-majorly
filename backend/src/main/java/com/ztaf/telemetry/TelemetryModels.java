package com.ztaf.telemetry;

import com.ztaf.domain.SecurityEventEntity;
import jakarta.validation.constraints.NotBlank;

import java.time.Instant;

/**
 * DTOs for CloudTrail IAM telemetry ingestion, simulation, and SSE streaming.
 */
public final class TelemetryModels {

    private TelemetryModels() {
    }

    public record ParsedTelemetryEvent(
            String eventSource,
            String eventName,
            String actorArn,
            String targetArn,
            String sourceIp,
            String rawPayload
    ) {
    }

    public record SecurityEventDto(
            Long id,
            String eventSource,
            String eventName,
            String actorArn,
            String targetArn,
            String sourceIp,
            String rawPayload,
            Instant receivedAt
    ) {
        public static SecurityEventDto fromEntity(SecurityEventEntity entity) {
            return new SecurityEventDto(
                    entity.getId(),
                    entity.getEventSource(),
                    entity.getEventName(),
                    entity.getActorArn(),
                    entity.getTargetArn(),
                    entity.getSourceIp(),
                    entity.getRawPayload(),
                    entity.getReceivedAt()
            );
        }
    }

    public record SimulationRequest(
            @NotBlank String scenario,
            String targetUser,
            String actorArn,
            String sourceIp
    ) {
    }
}
