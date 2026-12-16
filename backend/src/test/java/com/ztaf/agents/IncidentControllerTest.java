package com.ztaf.agents;

import com.ztaf.agents.AgentModels.IncidentDetailDto;
import com.ztaf.agents.AgentModels.IncidentSummaryDto;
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

@WebMvcTest(IncidentController.class)
class IncidentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AgentOrchestratorService orchestratorService;

    @Test
    void listsAndGetsIncidentDetail() throws Exception {
        IncidentSummaryDto summary = new IncidentSummaryDto(
                10L, 1L, "AttachUserPolicy — PRIVILEGE ESCALATION", "CRITICAL", 92, "OPEN", "Summary", Instant.now()
        );
        when(orchestratorService.listIncidents()).thenReturn(List.of(summary));
        when(orchestratorService.getIncidentDetail(10L))
                .thenReturn(new IncidentDetailDto(summary, List.of(), List.of(), null));

        mockMvc.perform(get("/api/v1/incidents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].severity").value("CRITICAL"));

        mockMvc.perform(get("/api/v1/incidents/10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finding.id").value(10));
    }
}
