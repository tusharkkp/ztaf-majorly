package com.ztaf.telemetry;

import com.ztaf.telemetry.TelemetryModels.SecurityEventDto;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TelemetryController.class)
class TelemetryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TelemetryIngestionService ingestionService;

    @MockitoBean
    private TelemetryStreamService streamService;

    @MockitoBean
    private SimulatorService simulatorService;

    @Test
    void listsAndSimulatesTelemetryEvents() throws Exception {
        SecurityEventDto dto = new SecurityEventDto(
                1L,
                "iam.amazonaws.com",
                "AttachUserPolicy",
                "arn:aws:iam::123456789012:user/dev-operator",
                "ztaf-demo-user",
                "198.51.100.42",
                "{}",
                Instant.parse("2026-12-17T00:00:00Z")
        );

        when(ingestionService.getRecentEvents()).thenReturn(List.of(dto));
        when(simulatorService.simulate(any())).thenReturn(dto);

        mockMvc.perform(get("/api/v1/telemetry/events"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].eventName").value("AttachUserPolicy"));

        mockMvc.perform(post("/api/v1/telemetry/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scenario\":\"ATTACH_ADMIN_POLICY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventName").value("AttachUserPolicy"));
    }
}
