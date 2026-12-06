package com.ord.ordsystem.events;

import com.ord.ordsystem.domain.DeliveryStatus;
import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Standard versioned Kafka event envelope persisted in {@code event_outbox}
 * and published by {@link com.ord.ordsystem.service.OutboxRelay}.
 */
public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        String version,
        OffsetDateTime occurredAt,
        UUID aggregateId,
        T payload
) {
    public static <T> EventEnvelope<T> v1(UUID eventId, String eventType, UUID aggregateId, T payload) {
        return new EventEnvelope<>(eventId, eventType, "1.0", OffsetDateTime.now(), aggregateId, payload);
    }

    public record TelemetryIngestedPayload(
            UUID vehicleId,
            String registrationNo,
            VehicleType vehicleType,
            VehicleStatus status,
            OffsetDateTime eventTime,
            double latitude,
            double longitude,
            double speedKph,
            Double headingDegrees,
            long sequence
    ) {}

    public record DeliveryAssignedPayload(
            UUID assignmentId,
            UUID deliveryId,
            UUID vehicleId,
            UUID driverId,
            DeliveryStatus status
    ) {}

    public record DeliveryStatusChangedPayload(
            UUID deliveryId,
            String reference,
            DeliveryStatus previousStatus,
            DeliveryStatus newStatus
    ) {}
}
