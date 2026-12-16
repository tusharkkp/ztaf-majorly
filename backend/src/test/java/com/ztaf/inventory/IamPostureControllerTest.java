package com.ztaf.inventory;

import com.ztaf.inventory.IamPostureModels.IamPostureFinding;
import com.ztaf.inventory.IamPostureModels.IamPostureSnapshot;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(IamPostureController.class)
class IamPostureControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IamPostureScannerService scannerService;

    @Test
    void getPostureReturnsSnapshot() throws Exception {
        IamPostureSnapshot snapshot = new IamPostureSnapshot(
                Instant.parse("2026-12-17T00:00:00Z"),
                "us-east-1",
                2,
                3,
                75,
                List.of(),
                List.of(),
                List.of(new IamPostureFinding(
                        "IAM_USER",
                        "ztaf-demo-user",
                        "arn:aws:iam::123456789012:user/ztaf-demo-user",
                        "CRITICAL",
                        "Overly permissive managed policy attached: AdministratorAccess",
                        "User has AdministratorAccess",
                        "DETACH_MANAGED_POLICY"
                ))
        );
        when(scannerService.getOrScanPosture()).thenReturn(snapshot);

        mockMvc.perform(get("/api/v1/iam/posture"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trustScore").value(75))
                .andExpect(jsonPath("$.totalUsers").value(2))
                .andExpect(jsonPath("$.findings[0].severity").value("CRITICAL"));
    }

    @Test
    void scanReturns503WhenAwsCredentialsAreMissing() throws Exception {
        when(scannerService.scanPosture()).thenThrow(SdkClientException.create("Unable to load credentials"));

        mockMvc.perform(post("/api/v1/iam/scan"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("Unable to scan AWS IAM"));
    }
}
