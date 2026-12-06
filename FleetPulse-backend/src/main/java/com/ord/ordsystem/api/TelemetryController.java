package com.ord.ordsystem.api;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.service.TelemetryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Tag(name = "Telemetry", description = "GPS location ingestion and vehicle location queries")
@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/api/v1/telemetry")
public class TelemetryController {

    private final TelemetryService service;

    public TelemetryController(TelemetryService service) {
        this.service = service;
    }

    /**
     * POST /api/v1/telemetry/locations
     * Ingest one location update. TELEMETRY_DEVICE role only.
     * Returns 202 Accepted with { eventId, status } per Appendix A.
     */
    @Operation(summary = "Ingest a single telemetry location update")
    @PostMapping("/locations")
    @PreAuthorize("hasRole('TELEMETRY_DEVICE')")
    public ResponseEntity<TelemetryAcceptedResponse> ingest(@Valid @RequestBody TelemetryRequest request) {
        String eventId = service.ingest(request);
        return ResponseEntity.accepted()
                .body(new TelemetryAcceptedResponse(eventId, "ACCEPTED"));
    }

    /**
     * POST /api/v1/telemetry/locations/batch
     * Bounded batch ingestion (max 100). TELEMETRY_DEVICE role only.
     */
    @Operation(summary = "Ingest a bounded batch of telemetry updates (max 100)")
    @PostMapping("/locations/batch")
    @PreAuthorize("hasRole('TELEMETRY_DEVICE')")
    public ResponseEntity<Void> ingestBatch(@Valid @RequestBody List<TelemetryRequest> requests) {
        if (requests.size() > 100)
            throw new com.ord.ordsystem.service.DomainException(
                    "BATCH_TOO_LARGE", "Batch size must not exceed 100 items", 400);
        requests.forEach(service::ingest);
        return ResponseEntity.accepted().build();
    }

    /**
     * GET /api/v1/telemetry/vehicles/{vehicleId}/latest
     * Latest known location. DISPATCHER+
     */
    @Operation(summary = "Get latest location for a vehicle")
    @GetMapping("/vehicles/{vehicleId}/latest")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public TelemetryResponse latest(@PathVariable UUID vehicleId) {
        return service.latest(vehicleId);
    }

    /**
     * GET /api/v1/telemetry/vehicles/{vehicleId}/history?from=&to=
     * Time-range location history. DISPATCHER, FLEET_MANAGER.
     */
    @Operation(summary = "Query retained location history for a vehicle")
    @GetMapping("/vehicles/{vehicleId}/history")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public List<TelemetryResponse> history(
            @PathVariable UUID vehicleId,
            @RequestParam OffsetDateTime from,
            @RequestParam OffsetDateTime to) {
        return service.history(vehicleId, from, to);
    }

    /**
     * GET /api/v1/telemetry/locations/latest
     * Snapshot of latest locations for all tracked vehicles (for Live Map initial load & reconnect).
     */
    @Operation(summary = "Get latest telemetry snapshot for all tracked vehicles")
    @GetMapping("/locations/latest")
    @PreAuthorize("hasAnyRole('DISPATCHER','FLEET_MANAGER','ADMIN')")
    public List<VehicleLocationSnapshot> latestSnapshots() {
        return service.latestSnapshots();
    }

    /**
     * GET /api/v1/telemetry/health/freshness
     * Operational summary of fresh/stale vehicle counts. ADMIN, FLEET_MANAGER.
     */
    @Operation(summary = "Freshness health summary (fresh/stale vehicle counts)")
    @GetMapping("/health/freshness")
    @PreAuthorize("hasAnyRole('ADMIN','FLEET_MANAGER')")
    public FreshnessResponse freshnessHealth() {
        return service.freshnessReport();
    }
}
