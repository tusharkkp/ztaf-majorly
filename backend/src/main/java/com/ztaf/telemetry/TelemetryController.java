package com.ztaf.telemetry;

import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;
import com.ztaf.telemetry.TelemetryModels.SimulationRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

/**
 * Exposes persisted IAM telemetry events, real-time SSE streaming, and demo simulation triggers.
 */
@RestController
@RequestMapping("/api/v1/telemetry")
public class TelemetryController {

    private final TelemetryIngestionService ingestionService;
    private final TelemetryStreamService streamService;
    private final SimulatorService simulatorService;

    public TelemetryController(
            TelemetryIngestionService ingestionService,
            TelemetryStreamService streamService,
            SimulatorService simulatorService) {
        this.ingestionService = ingestionService;
        this.streamService = streamService;
        this.simulatorService = simulatorService;
    }

    @GetMapping("/events")
    public List<SecurityEventDto> listEvents() {
        return ingestionService.getRecentEvents();
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents() {
        return streamService.subscribe();
    }

    @PostMapping("/simulate")
    public ResponseEntity<?> simulate(@Valid @RequestBody SimulationRequest request) {
        try {
            return ResponseEntity.ok(simulatorService.simulate(request));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}
