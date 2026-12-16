package com.ztaf.inventory;

import com.ztaf.inventory.IamPostureModels.IamPostureSnapshot;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import software.amazon.awssdk.core.exception.SdkException;

import java.util.Map;

/**
 * Exposes live AWS IAM posture inspection and on-demand scanning endpoints.
 */
@RestController
@RequestMapping("/api/v1/iam")
public class IamPostureController {

    private final IamPostureScannerService scannerService;

    public IamPostureController(IamPostureScannerService scannerService) {
        this.scannerService = scannerService;
    }

    @GetMapping("/posture")
    public ResponseEntity<?> getPosture() {
        try {
            IamPostureSnapshot snapshot = scannerService.getOrScanPosture();
            return ResponseEntity.ok(snapshot);
        } catch (SdkException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Unable to query AWS IAM",
                    "detail", ex.getMessage(),
                    "hint", "Configure AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY or an AWS CLI profile"
            ));
        }
    }

    @PostMapping("/scan")
    public ResponseEntity<?> triggerScan() {
        try {
            IamPostureSnapshot snapshot = scannerService.scanPosture();
            return ResponseEntity.ok(snapshot);
        } catch (SdkException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of(
                    "error", "Unable to scan AWS IAM",
                    "detail", ex.getMessage(),
                    "hint", "Configure AWS_ACCESS_KEY_ID / AWS_SECRET_ACCESS_KEY or an AWS CLI profile"
            ));
        }
    }
}
