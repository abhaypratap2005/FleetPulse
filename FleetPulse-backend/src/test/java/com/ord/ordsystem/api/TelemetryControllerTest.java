package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import com.ord.ordsystem.security.JwtTokenProvider;
import com.ord.ordsystem.security.SecurityConfig;
import com.ord.ordsystem.security.UserDetailsServiceImpl;
import com.ord.ordsystem.service.DomainException;
import com.ord.ordsystem.service.TelemetryService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TelemetryController.class)
@Import(SecurityConfig.class)
@DisplayName("TelemetryController — web slice tests")
class TelemetryControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    @MockitoBean TelemetryService       telemetryService;
    @MockitoBean JwtTokenProvider       jwtTokenProvider;
    @MockitoBean UserDetailsServiceImpl userDetailsService;

    @Test
    @DisplayName("POST /telemetry/locations — 202 Accepted with eventId for TELEMETRY_DEVICE")
    @WithMockUser(roles = "TELEMETRY_DEVICE")
    void ingest_returns202() throws Exception {
        UUID vehicleId = UUID.randomUUID();
        when(telemetryService.ingest(any())).thenReturn("evt-001");

        var body = new TelemetryRequest(vehicleId, OffsetDateTime.now(), 12.9716, 77.5946, 32.0, 90.0, 1L);

        mockMvc.perform(post("/api/v1/telemetry/locations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.eventId").value("evt-001"))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
    }

    @Test
    @DisplayName("POST /telemetry/locations — 422 on stale telemetry")
    @WithMockUser(roles = "TELEMETRY_DEVICE")
    void ingest_staleTimestamp_returns422() throws Exception {
        UUID vehicleId = UUID.randomUUID();
        when(telemetryService.ingest(any()))
                .thenThrow(new DomainException("STALE_TELEMETRY", "Telemetry timestamp is outside the accepted age window", 422));

        var body = new TelemetryRequest(vehicleId, OffsetDateTime.now().minusHours(1), 12.9716, 77.5946, 32.0, 90.0, 1L);

        mockMvc.perform(post("/api/v1/telemetry/locations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("STALE_TELEMETRY"));
    }

    @Test
    @DisplayName("POST /telemetry/locations — 403 for DISPATCHER role")
    @WithMockUser(roles = "DISPATCHER")
    void ingest_withDispatcher_returns403() throws Exception {
        var body = new TelemetryRequest(UUID.randomUUID(), OffsetDateTime.now(), 12.9716, 77.5946, 32.0, 90.0, 1L);

        mockMvc.perform(post("/api/v1/telemetry/locations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /telemetry/locations/latest — 200 snapshot list for DISPATCHER")
    @WithMockUser(roles = "DISPATCHER")
    void latestSnapshots_returnsList() throws Exception {
        UUID vehicleId = UUID.randomUUID();
        when(telemetryService.latestSnapshots()).thenReturn(List.of(
                new VehicleLocationSnapshot(vehicleId, "KA-01-FP-1", VehicleType.VAN, VehicleStatus.AVAILABLE,
                        OffsetDateTime.now(), 12.9716, 77.5946, 40.0, 180.0, 5L)));

        mockMvc.perform(get("/api/v1/telemetry/locations/latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].registrationNo").value("KA-01-FP-1"));
    }
}
