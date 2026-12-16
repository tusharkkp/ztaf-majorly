package com.ztaf.remediation;

import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import com.ztaf.remediation.RemediationModels.RemediationDecisionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

/**
 * Exposes IAM remediation action queue, HITL approve/reject controls, and pre/post audit logs.
 */
@RestController
@RequestMapping("/api/v1/remediations")
public class RemediationController {

    private final RemediationService remediationService;

    public RemediationController(RemediationService remediationService) {
        this.remediationService = remediationService;
    }

    @GetMapping
    public List<RemediationActionDto> listActions() {
        return remediationService.listActions();
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<?> approve(
            @PathVariable Long id,
            @RequestBody(required = false) RemediationDecisionRequest decision) {
        try {
            String actor = decision != null ? decision.actor() : null;
            return ResponseEntity.ok(remediationService.approveAndExecute(id, actor));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<?> reject(
            @PathVariable Long id,
            @RequestBody(required = false) RemediationDecisionRequest decision) {
        try {
            String actor = decision != null ? decision.actor() : null;
            String reason = decision != null ? decision.reason() : null;
            return ResponseEntity.ok(remediationService.reject(id, actor, reason));
        } catch (NoSuchElementException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        } catch (IllegalStateException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }
}
