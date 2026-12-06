package com.ord.ordsystem.service;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.config.KafkaConfig;
import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.events.EventEnvelope.TelemetryIngestedPayload;
import com.ord.ordsystem.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class TelemetryService {

    private final VehicleRepository vehicles;
    private final TelemetryRepository telemetry;
    private final OutboxService outboxService;
    private final RedisGeoService redisGeoService;
    private final LocationBroadcaster locationBroadcaster;
    private final MetricsConfig metrics;
    private final long maxAge;
    private final long futureSkew;
    private final long freshnessSeconds;

    public TelemetryService(VehicleRepository vehicles,
                            TelemetryRepository telemetry,
                            OutboxService outboxService,
                            RedisGeoService redisGeoService,
                            LocationBroadcaster locationBroadcaster,
                            MetricsConfig metrics,
                            @Value("${fleetpulse.telemetry.max-age-seconds}")    long maxAge,
                            @Value("${fleetpulse.telemetry.future-skew-seconds}") long futureSkew,
                            @Value("${fleetpulse.telemetry.freshness-seconds}")   long freshnessSeconds) {
        this.vehicles            = vehicles;
        this.telemetry           = telemetry;
        this.outboxService       = outboxService;
        this.redisGeoService     = redisGeoService;
        this.locationBroadcaster = locationBroadcaster;
        this.metrics             = metrics;
        this.maxAge              = maxAge;
        this.futureSkew          = futureSkew;
        this.freshnessSeconds    = freshnessSeconds;
    }

    /**
     * Validate and persist a telemetry point, write a transactional outbox event,
     * update Redis GEO, and broadcast over WebSocket.
     *
     * @return a stable eventId (UUID of the saved point) for the 202 response body.
     */
    @Transactional
    public String ingest(TelemetryRequest request) {
        Vehicle vehicle = vehicles.findById(request.vehicleId())
                .orElseThrow(() -> new DomainException("VEHICLE_NOT_FOUND", "Vehicle was not found", 404));

        OffsetDateTime now = OffsetDateTime.now();

        if (request.eventTime().isBefore(now.minusSeconds(maxAge)))
            throw new DomainException("STALE_TELEMETRY",
                    "Telemetry timestamp is outside the accepted age window", 422);

        if (request.eventTime().isAfter(now.plusSeconds(futureSkew)))
            throw new DomainException("FUTURE_TELEMETRY",
                    "Telemetry timestamp is too far in the future", 422);

        var latest = telemetry.findTopByVehicleIdOrderBySequenceDesc(vehicle.getId());
        if (latest.isPresent() && request.sequence() <= latest.get().getSequence())
            throw new DomainException("OUT_OF_ORDER_TELEMETRY",
                    "Telemetry sequence number must increase monotonically", 409);

        TelemetryPoint point = telemetry.save(new TelemetryPoint(
                vehicle, request.eventTime(), request.latitude(), request.longitude(),
                request.speedKph(), request.headingDegrees(), request.sequence()));

        // Phase 5: transactional outbox event for Kafka pipeline
        outboxService.enqueue(
                "Vehicle",
                vehicle.getId(),
                "TELEMETRY_INGESTED",
                KafkaConfig.TELEMETRY_TOPIC,
                vehicle.getId().toString(),
                new TelemetryIngestedPayload(
                        vehicle.getId(),
                        vehicle.getRegistrationNo(),
                        vehicle.getVehicleType(),
                        vehicle.getStatus(),
                        point.getEventTime(),
                        point.getLatitude(),
                        point.getLongitude(),
                        point.getSpeedKph(),
                        point.getHeadingDegrees(),
                        point.getSequence()
                )
        );

        // Phase 5: keep Redis GEO warm immediately (Kafka consumer also applies idempotently)
        redisGeoService.updateVehicleLocation(
                vehicle.getId(),
                vehicle.getRegistrationNo(),
                vehicle.getVehicleType(),
                vehicle.getStatus(),
                point.getEventTime(),
                point.getLatitude(),
                point.getLongitude(),
                point.getSpeedKph(),
                point.getHeadingDegrees(),
                point.getSequence()
        );

        // Phase 3: real-time WebSocket broadcast
        VehicleLocationSnapshot snapshot = VehicleLocationSnapshot.from(vehicle, point);
        locationBroadcaster.broadcastLocation(snapshot);

        // Phase 8: custom Micrometer metric
        metrics.incrementTelemetryIngest();

        return point.getId().toString();
    }

    /** Latest known location for a vehicle. */
    @Transactional(readOnly = true)
    public TelemetryResponse latest(UUID vehicleId) {
        var point = telemetry.findTopByVehicleIdOrderBySequenceDesc(vehicleId)
                .orElseThrow(() -> new DomainException("LOCATION_NOT_FOUND",
                        "No location is available for this vehicle", 404));
        return TelemetryResponse.from(vehicleId, point);
    }

    /** Latest telemetry snapshot across all tracked vehicles for Live Map initial load/reconnect. */
    @Transactional(readOnly = true)
    public List<VehicleLocationSnapshot> latestSnapshots() {
        return telemetry.findLatestPerVehicle().stream()
                .map(p -> VehicleLocationSnapshot.from(p.getVehicle(), p))
                .toList();
    }

    /** Time-range location history for a vehicle (newest first). */
    @Transactional(readOnly = true)
    public List<TelemetryResponse> history(UUID vehicleId, OffsetDateTime from, OffsetDateTime to) {
        if (from.isAfter(to))
            throw new DomainException("INVALID_RANGE", "'from' must be before 'to'", 400);
        return telemetry.findByVehicleIdAndEventTimeBetween(vehicleId, from, to)
                .stream()
                .map(p -> TelemetryResponse.from(vehicleId, p))
                .toList();
    }

    /** Operational freshness report: fresh vs stale vehicle counts. */
    @Transactional(readOnly = true)
    public FreshnessResponse freshnessReport() {
        OffsetDateTime since = OffsetDateTime.now().minusSeconds(freshnessSeconds);
        long total  = telemetry.countDistinctVehicles();
        long fresh  = telemetry.countDistinctVehiclesSince(since);
        long stale  = total - fresh;
        return new FreshnessResponse(fresh, stale, total, OffsetDateTime.now());
    }
}
