package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.security.JwtTokenProvider;
import com.ord.ordsystem.security.SecurityConfig;
import com.ord.ordsystem.security.UserDetailsServiceImpl;
import com.ord.ordsystem.service.DeliveryService;
import com.ord.ordsystem.service.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DeliveryController.class)
@Import(SecurityConfig.class)
@DisplayName("DeliveryController — web slice tests")
class DeliveryControllerTest {

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper mapper;

    @MockitoBean DeliveryService        deliveryService;
    @MockitoBean JwtTokenProvider       jwtTokenProvider;
    @MockitoBean UserDetailsServiceImpl userDetailsService;

    private Delivery sampleDelivery() {
        return new Delivery("ORD-001", DeliveryPriority.HIGH, 12.9716, 77.5946, 12.9352, 77.6245, VehicleType.VAN, "Fragile");
    }

    @Test
    @DisplayName("POST /deliveries — 201 Created for DISPATCHER")
    @WithMockUser(roles = "DISPATCHER")
    void create_withDispatcher_returns201() throws Exception {
        when(deliveryService.create(any())).thenReturn(sampleDelivery());

        var body = new CreateDeliveryRequest("ORD-001", DeliveryPriority.HIGH, 12.9716, 77.5946, 12.9352, 77.6245, VehicleType.VAN, "Fragile");

        mockMvc.perform(post("/api/v1/deliveries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reference").value("ORD-001"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    @DisplayName("POST /deliveries — 403 Forbidden for DRIVER")
    @WithMockUser(roles = "DRIVER")
    void create_withDriver_returns403() throws Exception {
        var body = new CreateDeliveryRequest("ORD-001", DeliveryPriority.HIGH, 12.9716, 77.5946, 12.9352, 77.6245, VehicleType.VAN, null);

        mockMvc.perform(post("/api/v1/deliveries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /deliveries — 200 paginated list")
    @WithMockUser(roles = "DISPATCHER")
    void list_returnsPage() throws Exception {
        when(deliveryService.list(any(), any(), any())).thenReturn(new PageImpl<>(List.of(sampleDelivery())));

        mockMvc.perform(get("/api/v1/deliveries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].reference").value("ORD-001"));
    }

    @Test
    @DisplayName("POST /deliveries/{id}/assignments — passes Idempotency-Key and returns 201")
    @WithMockUser(roles = "DISPATCHER")
    void assign_passesIdempotencyKey() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        when(deliveryService.assign(eq(deliveryId), any(), eq("idem-123")))
                .thenReturn(new AssignmentResponse(assignmentId, deliveryId, vehicleId, null, AssignmentStatus.ASSIGNED));

        mockMvc.perform(post("/api/v1/deliveries/" + deliveryId + "/assignments")
                        .header("Idempotency-Key", "idem-123")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(new AssignRequest(vehicleId, null)))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"));
    }

    @Test
    @DisplayName("POST /deliveries/{id}/start — 200 OK for DRIVER")
    @WithMockUser(roles = "DRIVER")
    void start_withDriver_returns200() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        Delivery d = sampleDelivery();
        d.setStatus(DeliveryStatus.IN_PROGRESS);
        when(deliveryService.start(deliveryId)).thenReturn(DeliveryResponse.from(d));

        mockMvc.perform(post("/api/v1/deliveries/" + deliveryId + "/start").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    @DisplayName("POST /deliveries/{id}/complete — 409 conflict when not IN_PROGRESS")
    @WithMockUser(roles = "DRIVER")
    void complete_stateConflict_returns409() throws Exception {
        UUID deliveryId = UUID.randomUUID();
        when(deliveryService.complete(deliveryId))
                .thenThrow(new DomainException("DELIVERY_STATE_CONFLICT", "Delivery must be IN_PROGRESS", 409));

        mockMvc.perform(post("/api/v1/deliveries/" + deliveryId + "/complete").with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DELIVERY_STATE_CONFLICT"));
    }
}
