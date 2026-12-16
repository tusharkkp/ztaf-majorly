package com.ztaf.api;

import com.ztaf.domain.FederatedSessionRepository;
import com.ztaf.domain.IncidentFindingRepository;
import com.ztaf.domain.RemediationActionRepository;
import com.ztaf.domain.SecurityEventRepository;
import com.ztaf.rag.KnowledgeVectorRepository;
import com.ztaf.remediation.GuardrailPolicyService;
import com.ztaf.remediation.RemediationModels.GuardrailPolicyDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DashboardController.class)
class DashboardControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SecurityEventRepository eventRepository;
    @MockitoBean
    private IncidentFindingRepository findingRepository;
    @MockitoBean
    private RemediationActionRepository actionRepository;
    @MockitoBean
    private FederatedSessionRepository sessionRepository;
    @MockitoBean
    private KnowledgeVectorRepository vectorRepository;
    @MockitoBean
    private GuardrailPolicyService guardrailPolicyService;

    @Test
    void summaryAggregatesLiveCounts() throws Exception {
        when(guardrailPolicyService.getActivePolicy())
                .thenReturn(new GuardrailPolicyDto("HITL_APPROVAL", 75, "system", Instant.now()));
        when(eventRepository.count()).thenReturn(4L);
        when(findingRepository.findTop50ByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(actionRepository.findTop50ByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(sessionRepository.findTop50ByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(vectorRepository.listChunks()).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/dashboard/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.guardrailMode").value("HITL_APPROVAL"))
                .andExpect(jsonPath("$.totalEvents").value(4));
    }
}
