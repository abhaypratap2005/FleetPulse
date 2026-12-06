package com.ord.ordsystem.api;

import com.ord.ordsystem.domain.*;
import jakarta.validation.constraints.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class ApiModels {
    private ApiModels() {}

    // --- Vehicle ---
    public record CreateVehicleRequest(
            @NotBlank @Size(max = 40) String registrationNo,
            @NotNull VehicleType vehicleType,
            @Positive int capacity) {}

    public record UpdateVehicleRequest(
            VehicleStatus status,
            VehicleType vehicleType,
            Integer capacity) {}

    public record VehicleResponse(
            UUID id,
            String registrationNo,
            VehicleType vehicleType,
            int capacity,
            VehicleStatus status,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
        public static VehicleResponse from(Vehicle v) {
            return new VehicleResponse(
                    v.getId(), v.getRegistrationNo(), v.getVehicleType(),
                    v.getCapacity(), v.getStatus(), v.getCreatedAt(), v.getUpdatedAt());
        }
    }

    // --- Telemetry ---
    public record TelemetryRequest(
            @NotNull UUID vehicleId,
            @NotNull OffsetDateTime eventTime,
            @DecimalMin("-90.0") @DecimalMax("90.0") double latitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double longitude,
            @PositiveOrZero double speedKph,
            @DecimalMin("0.0") @DecimalMax("360.0") Double headingDegrees,
            @PositiveOrZero long sequence) {}

    /** 202 Accepted response per Appendix A */
    public record TelemetryAcceptedResponse(String eventId, String status) {}

    public record TelemetryResponse(
            UUID vehicleId,
            OffsetDateTime eventTime,
            double latitude,
            double longitude,
            double speedKph,
            Double headingDegrees,
            long sequence) {
        public static TelemetryResponse from(UUID id, TelemetryPoint p) {
            return new TelemetryResponse(id, p.getEventTime(), p.getLatitude(),
                    p.getLongitude(), p.getSpeedKph(), p.getHeadingDegrees(), p.getSequence());
        }
    }

    // --- Delivery ---
    public record CreateDeliveryRequest(
            @NotBlank @Size(max = 80) String reference,
            @NotNull DeliveryPriority priority,
            @DecimalMin("-90.0") @DecimalMax("90.0") double pickupLatitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double pickupLongitude,
            @DecimalMin("-90.0") @DecimalMax("90.0") double dropoffLatitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double dropoffLongitude,
            VehicleType requiredVehicleType,
            @Size(max = 1000) String notes) {}

    public record UpdateDeliveryRequest(
            DeliveryPriority priority,
            @Size(max = 1000) String notes) {}

    /** Enriched delivery response with coordinates and timestamps */
    public record DeliveryResponse(
            UUID id,
            String reference,
            DeliveryPriority priority,
            DeliveryStatus status,
            double pickupLatitude,
            double pickupLongitude,
            double dropoffLatitude,
            double dropoffLongitude,
            VehicleType requiredVehicleType,
            String notes,
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
        public static DeliveryResponse from(Delivery d) {
            return new DeliveryResponse(
                    d.getId(), d.getReference(), d.getPriority(), d.getStatus(),
                    d.getPickupLatitude(), d.getPickupLongitude(),
                    d.getDropoffLatitude(), d.getDropoffLongitude(),
                    d.getRequiredVehicleType(), d.getNotes(),
                    d.getCreatedAt(), d.getUpdatedAt());
        }
    }

    // --- Dispatch ---

    /** Request body for POST /deliveries/{id}/candidates per Appendix A */
    public record CandidateSearchRequest(
            @DecimalMin("-90.0") @DecimalMax("90.0") double pickupLatitude,
            @DecimalMin("-180.0") @DecimalMax("180.0") double pickupLongitude,
            @Positive @Max(50_000) int radiusMeters,
            @Positive @Max(100) int limit,
            VehicleType requiredVehicleType) {}

    /** distanceMeters per Appendix A: "distanceMeters": 412 */
    public record CandidateResponse(
            UUID vehicleId,
            String registrationNo,
            VehicleType vehicleType,
            double distanceMeters,
            VehicleStatus status) {}

    /** Request body for POST /deliveries/{id}/assignments per Appendix A */
    public record AssignRequest(
            @NotNull UUID vehicleId,
            UUID driverId) {}

    /** Assignment response includes driverId per Appendix A */
    public record AssignmentResponse(
            UUID assignmentId,
            UUID deliveryId,
            UUID vehicleId,
            UUID driverId,
            AssignmentStatus status) {}

    // --- Error ---

    public record FieldError(String field, String message) {}

    /** Error body per doc: timestamp, status, code, message, path, correlationId, fieldErrors */
    public record ErrorResponse(
            OffsetDateTime timestamp,
            int status,
            String code,
            String message,
            String path,
            String correlationId,
            List<FieldError> fieldErrors) {}

    // --- Telemetry health & live snapshot ---

    /** Operational freshness summary returned by GET /telemetry/health/freshness */
    public record FreshnessResponse(
            long freshVehicles,
            long staleVehicles,
            long totalTracked,
            OffsetDateTime reportedAt) {}

    /** Live snapshot payload pushed over WebSocket (/topic/vehicles) and returned by snapshot endpoint */
    public record VehicleLocationSnapshot(
            UUID vehicleId,
            String registrationNo,
            VehicleType vehicleType,
            VehicleStatus status,
            OffsetDateTime eventTime,
            double latitude,
            double longitude,
            double speedKph,
            Double headingDegrees,
            long sequence) {
        public static VehicleLocationSnapshot from(Vehicle v, TelemetryPoint p) {
            return new VehicleLocationSnapshot(
                    v.getId(),
                    v.getRegistrationNo(),
                    v.getVehicleType(),
                    v.getStatus(),
                    p.getEventTime(),
                    p.getLatitude(),
                    p.getLongitude(),
                    p.getSpeedKph(),
                    p.getHeadingDegrees(),
                    p.getSequence());
        }
    }
}
