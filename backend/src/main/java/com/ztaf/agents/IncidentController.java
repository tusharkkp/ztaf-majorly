package com.ztaf.agents;

import com.ztaf.agents.AgentModels.IncidentDetailDto;
import com.ztaf.agents.AgentModels.IncidentSummaryDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Exposes Zero Trust IAM findings, explainable 4-stage AI reasoning traces, and event analysis triggers.
 */
@RestController
@RequestMapping("/api/v1/incidents")
public class IncidentController {

    private final AgentOrchestratorService orchestratorService;

    public IncidentController(AgentOrchestratorService orchestratorService) {
        this.orchestratorService = orchestratorService;
    }

    @GetMapping
    public List<IncidentSummaryDto> listIncidents() {
        return orchestratorService.listIncidents();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getIncident(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(orchestratorService.getIncidentDetail(id));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/analyze/{eventId}")
    public ResponseEntity<?> analyzeEvent(@PathVariable Long eventId) {
        try {
            IncidentDetailDto detail = orchestratorService.analyzeEventById(eventId);
            return ResponseEntity.ok(detail);
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }
}
