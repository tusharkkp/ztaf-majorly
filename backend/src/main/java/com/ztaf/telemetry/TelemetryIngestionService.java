package com.ztaf.telemetry;

import com.ztaf.domain.SecurityEventEntity;
import com.ztaf.domain.SecurityEventRepository;
import com.ztaf.telemetry.TelemetryModels.ParsedTelemetryEvent;
import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Parses, persists, broadcasts, and publishes incoming IAM/STS security events for AI analysis.
 */
@Service
public class TelemetryIngestionService {

    private final CloudTrailEventParser parser;
    private final SecurityEventRepository repository;
    private final TelemetryStreamService streamService;
    private final ApplicationEventPublisher eventPublisher;

    public TelemetryIngestionService(
            CloudTrailEventParser parser,
            SecurityEventRepository repository,
            TelemetryStreamService streamService,
            ApplicationEventPublisher eventPublisher) {
        this.parser = parser;
        this.repository = repository;
        this.streamService = streamService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public SecurityEventDto ingestRawJson(String rawJson) {
        ParsedTelemetryEvent parsed = parser.parse(rawJson);

        SecurityEventEntity entity = new SecurityEventEntity();
        entity.setEventSource(parsed.eventSource());
        entity.setEventName(parsed.eventName());
        entity.setActorArn(parsed.actorArn());
        entity.setTargetArn(parsed.targetArn());
        entity.setSourceIp(parsed.sourceIp());
        entity.setRawPayload(parsed.rawPayload());

        SecurityEventEntity saved = repository.save(entity);
        SecurityEventDto dto = SecurityEventDto.fromEntity(saved);
        streamService.publishEvent("telemetry-event", dto);
        eventPublisher.publishEvent(new TelemetryIngestedEvent(saved));
        return dto;
    }

    @Transactional(readOnly = true)
    public List<SecurityEventDto> getRecentEvents() {
        return repository.findTop50ByOrderByReceivedAtDesc().stream()
                .map(SecurityEventDto::fromEntity)
                .toList();
    }
}
