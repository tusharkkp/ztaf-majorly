package com.ztaf.federation;

import com.ztaf.federation.FederationModels.FederatedSessionDto;
import com.ztaf.federation.FederationModels.FederatedSessionIssueResponse;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(JitFederationController.class)
class JitFederationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JitFederationService federationService;

    @Test
    void requestAndApproveFederatedSession() throws Exception {
        Instant now = Instant.parse("2026-12-17T00:00:00Z");
        FederatedSessionDto pending = new FederatedSessionDto(
                10L, "dev-alice", "arn:aws:iam::123456789012:role/ztaf-demo-readonly-role",
                900, 15, "PENDING_APPROVAL", "OK", "ztaf-dev-alice", "Audit", "{}", null, null, null, now
        );
        FederatedSessionDto active = new FederatedSessionDto(
                10L, "dev-alice", "arn:aws:iam::123456789012:role/ztaf-demo-readonly-role",
                900, 15, "ACTIVE", "OK", "ztaf-dev-alice", "Audit", "{}", "sec-admin", null, now.plusSeconds(900), now
        );

        when(federationService.listSessions()).thenReturn(List.of(pending));
        when(federationService.requestAccess(any())).thenReturn(pending);
        when(federationService.approveSession(eq(10L), eq("sec-admin")))
                .thenReturn(new FederatedSessionIssueResponse(active, "https://signin.aws.amazon.com/federation?Action=login"));

        mockMvc.perform(get("/api/v1/federation/sessions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING_APPROVAL"));

        mockMvc.perform(post("/api/v1/federation/requests")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "requester": "dev-alice",
                                  "roleArn": "arn:aws:iam::123456789012:role/ztaf-demo-readonly-role",
                                  "durationSeconds": 900,
                                  "scopePreset": "IAM_READ_ONLY",
                                  "justification": "Audit"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10));

        mockMvc.perform(post("/api/v1/federation/sessions/10/approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actor\":\"sec-admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.session.status").value("ACTIVE"))
                .andExpect(jsonPath("$.federatedUrl").value("https://signin.aws.amazon.com/federation?Action=login"));
    }
}
