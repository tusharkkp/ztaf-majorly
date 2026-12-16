package com.ztaf.remediation;

import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import com.ztaf.remediation.RemediationModels.RemediationActionDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({RemediationController.class, GuardrailController.class})
class RemediationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RemediationService remediationService;

    @MockitoBean
    private GuardrailPolicyService guardrailPolicyService;

    @Test
    void approvesRemediationAndUpdatesGuardrailMode() throws Exception {
        RemediationActionDto executed = new RemediationActionDto(
                5L, 10L, "DETACH_MANAGED_POLICY", "{\"userName\":\"ztaf-demo-user\"}",
                "HITL_APPROVAL", "EXECUTED", "{}", "{}", "sec-admin", null, Instant.now(), Instant.now()
        );
        when(remediationService.listActions()).thenReturn(List.of(executed));
        when(remediationService.approveAndExecute(eq(5L), eq("sec-admin"))).thenReturn(executed);
        when(guardrailPolicyService.updatePolicy(any()))
                .thenReturn(new GuardrailPolicyDto("AUTO_REMEDIATE", 75, "sec-admin", Instant.now()));

        mockMvc.perform(get("/api/v1/remediations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].playbookName").value("DETACH_MANAGED_POLICY"));

        mockMvc.perform(post("/api/v1/remediations/5/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actor\":\"sec-admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EXECUTED"));

        mockMvc.perform(put("/api/v1/guardrails")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mode\":\"AUTO_REMEDIATE\",\"autoRemediateMaxRisk\":75,\"updatedBy\":\"sec-admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("AUTO_REMEDIATE"));
    }
}
