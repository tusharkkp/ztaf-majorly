package com.ztaf.federation;

import com.ztaf.federation.FederationModels.FederatedSessionDto;
import com.ztaf.federation.FederationModels.HitlDecisionRequest;
import com.ztaf.federation.FederationModels.JitAccessRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Exposes JIT Federated AWS Console access request and HITL approval endpoints.
 */
@RestController
@RequestMapping("/api/v1/federation")
public class JitFederationController {

    private final JitFederationService federationService;

    public JitFederationController(JitFederationService federationService) {
        this.federationService = federationService;
    }

    @GetMapping("/sessions")
    public List<FederatedSessionDto> listSessions() {
        return federationService.listSessions();
    }

    @PostMapping("/requests")
    public ResponseEntity<?> requestAccess(@Valid @RequestBody JitAccessRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(federationService.requestAccess(request));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/sessions/{id}/approve")
    public ResponseEntity<?> approveSession(
            @PathVariable Long id,
            @RequestBody(required = false) HitlDecisionRequest decision) {
        try {
            String actor = decision != null ? decision.actor() : null;
            return ResponseEntity.ok(federationService.approveSession(id, actor));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (SdkException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "STS AssumeRole failed",
                    "detail", ex.getMessage()
            ));
        }
    }

    @PostMapping("/sessions/{id}/reject")
    public ResponseEntity<?> rejectSession(
            @PathVariable Long id,
            @RequestBody(required = false) HitlDecisionRequest decision) {
        try {
            String actor = decision != null ? decision.actor() : null;
            String reason = decision != null ? decision.reason() : null;
            return ResponseEntity.ok(federationService.rejectSession(id, actor, reason));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}
