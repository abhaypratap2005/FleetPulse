package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import com.ord.ordsystem.service.TelemetryService;
import com.ord.ordsystem.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@Tag(name = "Vehicles", description = "Vehicle registration and status management")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/vehicles")
public class VehicleController {

    private final VehicleService    service;
    private final TelemetryService  telemetryService;

    public VehicleController(VehicleService service, TelemetryService telemetryService) {
        this.service          = service;
        this.telemetryService = telemetryService;
    }

    /** POST /api/v1/vehicles — FLEET_MANAGER or ADMIN */
    @Operation(summary = "Register a new vehicle")
    @PostMapping
    @PreAuthorize("hasAnyRole('FLEET_MANAGER','ADMIN')")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(VehicleResponse.from(service.create(request)));
    }

    /**
     * GET /api/v1/vehicles
     * Optional filters: status and vehicleType. Available to DISPATCHER+.
     */
    @Operation(summary = "List vehicles with optional status/type filters")
    @GetMapping
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public List<VehicleResponse> list(
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(required = false) VehicleType vehicleType) {
        return service.list(status, vehicleType).stream()
                .map(VehicleResponse::from)
                .toList();
    }

    /** GET /api/v1/vehicles/{id} — vehicle details. DISPATCHER+ */
    @Operation(summary = "Get vehicle details")
    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public VehicleResponse get(@PathVariable UUID id) {
        return VehicleResponse.from(service.get(id));
    }

    /** PATCH /api/v1/vehicles/{id} — update status/capability. FLEET_MANAGER, ADMIN */
    @Operation(summary = "Update vehicle capability or status")
    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('FLEET_MANAGER','ADMIN')")
    public VehicleResponse update(@PathVariable UUID id,
                                  @RequestBody UpdateVehicleRequest request) {
        return VehicleResponse.from(service.update(id, request));
    }

    /**
     * GET /api/v1/vehicles/{id}/location/latest
     * Returns the latest telemetry point for the vehicle. DISPATCHER+
     */
    @Operation(summary = "Get latest vehicle location")
    @GetMapping("/{id}/location/latest")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public TelemetryResponse latestLocation(@PathVariable UUID id) {
        service.get(id); // ensures vehicle exists → 404 if not
        return telemetryService.latest(id);
    }
}
