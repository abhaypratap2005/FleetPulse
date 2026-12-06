package com.ord.ordsystem.api;

import tools.jackson.databind.ObjectMapper;
import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.security.JwtTokenProvider;
import com.ord.ordsystem.security.SecurityConfig;
import com.ord.ordsystem.security.UserDetailsServiceImpl;
import com.ord.ordsystem.service.DomainException;
import com.ord.ordsystem.service.VehicleService;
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

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(VehicleController.class)
@Import(SecurityConfig.class)
@DisplayName("VehicleController — web slice tests")
class VehicleControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    @MockitoBean VehicleService         vehicleService;
    @MockitoBean TelemetryService       telemetryService;
    @MockitoBean JwtTokenProvider       jwtTokenProvider;
    @MockitoBean UserDetailsServiceImpl userDetailsService;

    // ── Helper factories ──────────────────────────────────────

    private Vehicle mockVehicle() {
        return new Vehicle("KA-01-AB-9999", VehicleType.VAN, 500);
    }

    // ── POST /vehicles ────────────────────────────────────────

    @Test
    @DisplayName("POST /vehicles — 201 Created with FLEET_MANAGER role")
    @WithMockUser(roles = "FLEET_MANAGER")
    void create_withFleetManagerRole_returns201() throws Exception {
        Vehicle v = mockVehicle();
        when(vehicleService.create(any())).thenReturn(v);

        var body = new CreateVehicleRequest("KA-01-AB-9999", VehicleType.VAN, 500);

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.registrationNo").value("KA-01-AB-9999"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    @Test
    @DisplayName("POST /vehicles — 403 Forbidden with DISPATCHER role")
    @WithMockUser(roles = "DISPATCHER")
    void create_withDispatcherRole_returns403() throws Exception {
        var body = new CreateVehicleRequest("KA-01-AB-9999", VehicleType.VAN, 500);

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /vehicles — 401 Unauthorized without authentication")
    void create_withoutAuth_returns401() throws Exception {
        var body = new CreateVehicleRequest("KA-01-AB-9999", VehicleType.VAN, 500);

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("POST /vehicles — 422 on blank registrationNo (validation)")
    @WithMockUser(roles = "FLEET_MANAGER")
    void create_blankRegistrationNo_returns422() throws Exception {
        var body = new CreateVehicleRequest("", VehicleType.VAN, 500);

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    @DisplayName("POST /vehicles — 409 on duplicate registration")
    @WithMockUser(roles = "FLEET_MANAGER")
    void create_duplicateRegistration_returns409() throws Exception {
        when(vehicleService.create(any()))
                .thenThrow(new DomainException("VEHICLE_EXISTS", "Registration number is already registered", 409));

        var body = new CreateVehicleRequest("DUPE-REG", VehicleType.VAN, 500);

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VEHICLE_EXISTS"));
    }

    // ── GET /vehicles ─────────────────────────────────────────

    @Test
    @DisplayName("GET /vehicles — 200 OK with DISPATCHER role")
    @WithMockUser(roles = "DISPATCHER")
    void list_withDispatcherRole_returns200() throws Exception {
        when(vehicleService.list(any(), any())).thenReturn(List.of(mockVehicle()));

        mockMvc.perform(get("/api/v1/vehicles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].registrationNo").value("KA-01-AB-9999"));
    }

    // ── GET /vehicles/{id} ────────────────────────────────────

    @Test
    @DisplayName("GET /vehicles/{id} — 404 when vehicle not found")
    @WithMockUser(roles = "DISPATCHER")
    void get_notFound_returns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(vehicleService.get(id))
                .thenThrow(new DomainException("VEHICLE_NOT_FOUND", "Vehicle was not found", 404));

        mockMvc.perform(get("/api/v1/vehicles/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("VEHICLE_NOT_FOUND"));
    }

    // ── ErrorResponse shape ───────────────────────────────────

    @Test
    @DisplayName("error response includes correlationId field")
    @WithMockUser(roles = "FLEET_MANAGER")
    void errorResponse_hasCorrelationId() throws Exception {
        when(vehicleService.create(any()))
                .thenThrow(new DomainException("VEHICLE_EXISTS", "Already exists", 409));

        mockMvc.perform(post("/api/v1/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(
                                new CreateVehicleRequest("X", VehicleType.VAN, 500)))
                        .with(csrf()))
                .andExpect(jsonPath("$.correlationId").isNotEmpty());
    }
}
