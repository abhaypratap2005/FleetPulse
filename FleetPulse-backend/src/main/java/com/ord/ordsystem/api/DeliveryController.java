package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.DeliveryPriority;
import com.ord.ordsystem.domain.DeliveryStatus;
import com.ord.ordsystem.service.DeliveryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Deliveries", description = "Delivery lifecycle and dispatch assignment")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/deliveries")
public class DeliveryController {

    private final DeliveryService service;

    public DeliveryController(DeliveryService service) {
        this.service = service;
    }

    /** POST /api/v1/deliveries — DISPATCHER */
    @Operation(summary = "Create a new delivery task")
    @PostMapping
    @PreAuthorize("hasRole('DISPATCHER')")
    public ResponseEntity<DeliveryResponse> create(@Valid @RequestBody CreateDeliveryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(DeliveryResponse.from(service.create(request)));
    }

    /**
     * GET /api/v1/deliveries
     * Paginated, filterable by status and priority. DISPATCHER+
     */
    @Operation(summary = "List deliveries with optional status/priority filters (paginated)")
    @GetMapping
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public Page<DeliveryResponse> list(
            @RequestParam(required = false) DeliveryStatus status,
            @RequestParam(required = false) DeliveryPriority priority,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        // Clamp page size per doc: size <= 100
        int clampedSize = Math.min(size, 100);
        var pageable = PageRequest.of(page, clampedSize, Sort.by("createdAt").descending());
        return service.list(status, priority, pageable).map(DeliveryResponse::from);
    }

    /** GET /api/v1/deliveries/{id} — delivery details with coordinates. DISPATCHER+ */
    @Operation(summary = "Get delivery details")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public DeliveryResponse get(@PathVariable UUID id) {
        return DeliveryResponse.from(service.get(id));
    }

    /**
     * PATCH /api/v1/deliveries/{id}
     * Update permitted fields (priority, notes) while delivery is PENDING. DISPATCHER.
     */
    @Operation(summary = "Update delivery fields while PENDING")
    @PatchMapping("/{id}")
    @PreAuthorize("hasRole('DISPATCHER')")
    public DeliveryResponse update(@PathVariable UUID id,
                                   @Valid @RequestBody UpdateDeliveryRequest request) {
        return DeliveryResponse.from(service.update(id, request));
    }

    /**
     * POST /api/v1/deliveries/{id}/candidates
     * Find eligible nearby vehicles. DISPATCHER.
     */
    @Operation(summary = "Find eligible nearby vehicles for a delivery pickup")
    @PostMapping("/{id}/candidates")
    @PreAuthorize("hasRole('DISPATCHER')")
    public List<CandidateResponse> candidates(@PathVariable UUID id,
                                              @Valid @RequestBody CandidateSearchRequest request) {
        return service.candidates(id, request);
    }

    /**
     * POST /api/v1/deliveries/{id}/assignments
     * Assign vehicle (+optional driver). Accepts Idempotency-Key header. DISPATCHER.
     */
    @Operation(summary = "Assign a vehicle to a delivery")
    @PostMapping("/{id}/assignments")
    @PreAuthorize("hasRole('DISPATCHER')")
    public ResponseEntity<AssignmentResponse> assign(
            @PathVariable UUID id,
            @Valid @RequestBody AssignRequest request,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.assign(id, request, idempotencyKey));
    }

    /**
     * DELETE /api/v1/deliveries/{id}/assignment
     * Cancel/release the active assignment. DISPATCHER.
     */
    @Operation(summary = "Cancel the active assignment for a delivery")
    @DeleteMapping("/{id}/assignment")
    @PreAuthorize("hasRole('DISPATCHER')")
    public ResponseEntity<Void> cancelAssignment(@PathVariable UUID id) {
        service.cancelAssignment(id);
        return ResponseEntity.noContent().build();
    }

    /** POST /api/v1/deliveries/{id}/start — DRIVER or DISPATCHER */
    @Operation(summary = "Mark delivery as IN_PROGRESS")
    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('DRIVER','DISPATCHER')")
    public DeliveryResponse start(@PathVariable UUID id) {
        return service.start(id);
    }

    /** POST /api/v1/deliveries/{id}/complete — DRIVER or DISPATCHER */
    @Operation(summary = "Complete a delivery")
    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('DRIVER','DISPATCHER')")
    public DeliveryResponse complete(@PathVariable UUID id) {
        return service.complete(id);
    }

    /** POST /api/v1/deliveries/{id}/fail — DRIVER or DISPATCHER */
    @Operation(summary = "Record delivery failure")
    @PostMapping("/{id}/fail")
    @PreAuthorize("hasAnyRole('DRIVER','DISPATCHER')")
    public DeliveryResponse fail(@PathVariable UUID id) {
        return service.fail(id);
    }
}
