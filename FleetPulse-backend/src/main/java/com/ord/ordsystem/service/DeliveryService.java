package com.ord.ordsystem.service;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.config.KafkaConfig;
import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.events.EventEnvelope.DeliveryAssignedPayload;
import com.ord.ordsystem.events.EventEnvelope.DeliveryStatusChangedPayload;
import com.ord.ordsystem.repository.*;
import com.ord.ordsystem.service.RedisGeoService.GeoCandidate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DeliveryService {

    private final DeliveryRepository deliveries;
    private final VehicleRepository vehicles;
    private final AssignmentRepository assignments;
    private final TelemetryRepository telemetry;
    private final IdempotencyRecordRepository idempotencyRepo;
    private final RedisGeoService redisGeoService;
    private final OutboxService outboxService;
    private final LocationBroadcaster locationBroadcaster;
    private final MetricsConfig metrics;
    private final ObjectMapper objectMapper;

    public DeliveryService(DeliveryRepository deliveries,
                           VehicleRepository vehicles,
                           AssignmentRepository assignments,
                           TelemetryRepository telemetry,
                           IdempotencyRecordRepository idempotencyRepo,
                           RedisGeoService redisGeoService,
                           OutboxService outboxService,
                           LocationBroadcaster locationBroadcaster,
                           MetricsConfig metrics,
                           ObjectMapper objectMapper) {
        this.deliveries          = deliveries;
        this.vehicles            = vehicles;
        this.assignments         = assignments;
        this.telemetry           = telemetry;
        this.idempotencyRepo     = idempotencyRepo;
        this.redisGeoService     = redisGeoService;
        this.outboxService       = outboxService;
        this.locationBroadcaster = locationBroadcaster;
        this.metrics             = metrics;
        this.objectMapper        = objectMapper;
    }

    @Transactional
    public Delivery create(CreateDeliveryRequest r) {
        if (deliveries.existsByReference(r.reference()))
            throw new DomainException("DELIVERY_EXISTS", "Delivery reference is already registered", 409);
        Delivery saved = deliveries.save(new Delivery(r.reference(), r.priority(), r.pickupLatitude(), r.pickupLongitude(),
                r.dropoffLatitude(), r.dropoffLongitude(), r.requiredVehicleType(), r.notes()));
        locationBroadcaster.broadcastDeliveryUpdate(DeliveryResponse.from(saved));
        return saved;
    }

    @Transactional(readOnly = true)
    public Delivery get(UUID id) {
        return deliveries.findById(id)
                .orElseThrow(() -> new DomainException("DELIVERY_NOT_FOUND", "Delivery was not found", 404));
    }

    /** Paginated, optionally filtered delivery list for GET /deliveries. */
    @Transactional(readOnly = true)
    public Page<Delivery> list(DeliveryStatus status, DeliveryPriority priority, Pageable pageable) {
        if (status != null && priority != null)
            return deliveries.findByStatusAndPriority(status, priority, pageable);
        if (status != null)
            return deliveries.findByStatus(status, pageable);
        if (priority != null)
            return deliveries.findByPriority(priority, pageable);
        return deliveries.findAll(pageable);
    }

    @Transactional
    public Delivery update(UUID id, UpdateDeliveryRequest r) {
        Delivery d = get(id);
        if (d.getStatus() != DeliveryStatus.PENDING)
            throw new DomainException("DELIVERY_STATE_CONFLICT", "Only PENDING deliveries can be updated", 409);
        d.update(r.priority(), r.notes());
        Delivery saved = deliveries.save(d);
        locationBroadcaster.broadcastDeliveryUpdate(DeliveryResponse.from(saved));
        return saved;
    }

    /**
     * Find candidate vehicles near the delivery pickup point.
     * Uses Redis GEOSEARCH when available, falling back to PostgreSQL Haversine when Redis is cold/disabled.
     */
    @Transactional(readOnly = true)
    public List<CandidateResponse> candidates(UUID deliveryId, CandidateSearchRequest req) {
        Delivery d = get(deliveryId);
        double lat = req.pickupLatitude();
        double lon = req.pickupLongitude();
        int radiusMeters = req.radiusMeters();
        double radiusKm = radiusMeters / 1000.0;
        int limit = req.limit();
        VehicleType required = req.requiredVehicleType() != null ? req.requiredVehicleType()
                : d.getRequiredVehicleType();

        // Phase 5: Try Redis GEOSEARCH first
        List<GeoCandidate> geoHits = redisGeoService.findNearby(lat, lon, radiusMeters, Math.max(limit * 4, 50));
        if (!geoHits.isEmpty()) {
            List<UUID> ids = geoHits.stream().map(GeoCandidate::vehicleId).toList();
            Map<UUID, Vehicle> vehicleMap = vehicles.findAllById(ids).stream()
                    .collect(Collectors.toMap(Vehicle::getId, Function.identity()));

            return geoHits.stream()
                    .map(hit -> {
                        Vehicle v = vehicleMap.get(hit.vehicleId());
                        if (v == null) return null;
                        if (v.getStatus() != VehicleStatus.AVAILABLE) return null;
                        if (required != null && required != v.getVehicleType()) return null;
                        return new CandidateResponse(
                                v.getId(), v.getRegistrationNo(), v.getVehicleType(),
                                hit.distanceMeters(), v.getStatus());
                    })
                    .filter(Objects::nonNull)
                    .limit(limit)
                    .toList();
        }

        // Fallback: DB Haversine over available vehicles
        return vehicles.findByStatus(VehicleStatus.AVAILABLE).stream()
                .filter(v -> required == null || required == v.getVehicleType())
                .map(v -> telemetry.findTopByVehicleIdOrderBySequenceDesc(v.getId())
                        .map(p -> {
                            double distKm = distanceKm(lat, lon, p.getLatitude(), p.getLongitude());
                            return new CandidateResponse(
                                    v.getId(), v.getRegistrationNo(), v.getVehicleType(),
                                    distKm * 1000.0,
                                    v.getStatus());
                        })
                        .orElse(null))
                .filter(Objects::nonNull)
                .filter(c -> c.distanceMeters() / 1000.0 <= radiusKm)
                .sorted(Comparator.comparingDouble(CandidateResponse::distanceMeters))
                .limit(limit)
                .toList();
    }

    @Transactional
    public AssignmentResponse assign(UUID deliveryId, AssignRequest req) {
        return assign(deliveryId, req, null);
    }

    /**
     * Assign a vehicle (and optionally a driver) to a delivery.
     * Supports persistent {@code Idempotency-Key} replay protection, uses a pessimistic write lock
     * on the vehicle to prevent concurrent assignment, and writes a transactional outbox event.
     */
    @Transactional
    public AssignmentResponse assign(UUID deliveryId, AssignRequest req, String idempotencyKey) {
        String normalizedKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        String requestHash = normalizedKey != null ? hashAssignRequest(deliveryId, req) : null;

        if (normalizedKey != null) {
            Optional<IdempotencyRecord> existing = idempotencyRepo.findById(normalizedKey);
            if (existing.isPresent()) {
                IdempotencyRecord rec = existing.get();
                if (!rec.getRequestHash().equals(requestHash)) {
                    throw new DomainException("IDEMPOTENCY_KEY_CONFLICT",
                            "Idempotency-Key was already used with a different assignment payload", 409);
                }
                return objectMapper.readValue(rec.getResponseBody(), AssignmentResponse.class);
            }
        }

        try {
            Delivery delivery = deliveries.findById(deliveryId)
                    .orElseThrow(() -> new DomainException("DELIVERY_NOT_FOUND", "Delivery was not found", 404));
            Vehicle vehicle = vehicles.findByIdForUpdate(req.vehicleId())
                    .orElseThrow(() -> new DomainException("VEHICLE_NOT_FOUND", "Vehicle was not found", 404));

            if (delivery.getStatus() != DeliveryStatus.PENDING)
                throw new DomainException("DELIVERY_STATE_CONFLICT", "Delivery is not awaiting assignment", 409);

            if (vehicle.getStatus() != VehicleStatus.AVAILABLE ||
                    assignments.existsByVehicleIdAndStatusIn(req.vehicleId(),
                            List.of(AssignmentStatus.ASSIGNED, AssignmentStatus.IN_PROGRESS)))
                throw new DomainException("VEHICLE_ALREADY_ASSIGNED", "Vehicle is no longer available", 409);

            if (delivery.getRequiredVehicleType() != null &&
                    delivery.getRequiredVehicleType() != vehicle.getVehicleType())
                throw new DomainException("VEHICLE_INELIGIBLE", "Vehicle does not meet delivery requirements", 409);

            var assignment = assignments.save(new DispatchAssignment(delivery, vehicle, req.driverId()));
            vehicle.setStatus(VehicleStatus.ASSIGNED);
            delivery.setStatus(DeliveryStatus.ASSIGNED);

            outboxService.enqueue(
                    "Delivery",
                    deliveryId,
                    "DELIVERY_ASSIGNED",
                    KafkaConfig.DISPATCH_TOPIC,
                    deliveryId.toString(),
                    new DeliveryAssignedPayload(
                            assignment.getId(), deliveryId, req.vehicleId(), req.driverId(), DeliveryStatus.ASSIGNED)
            );

            AssignmentResponse response = new AssignmentResponse(
                    assignment.getId(), deliveryId, req.vehicleId(), req.driverId(), assignment.getStatus());

            if (normalizedKey != null) {
                idempotencyRepo.save(new IdempotencyRecord(
                        normalizedKey, requestHash, objectMapper.writeValueAsString(response)));
            }

            metrics.incrementDispatchAttempt("success");
            locationBroadcaster.broadcastDeliveryUpdate(DeliveryResponse.from(delivery));

            return response;
        } catch (DomainException ex) {
            if (ex.getStatus() == 409) {
                metrics.incrementDispatchAttempt("conflict");
            } else {
                metrics.incrementDispatchAttempt("error");
            }
            throw ex;
        }
    }

    /** Cancel the active assignment for a delivery (returns vehicle to AVAILABLE). */
    @Transactional
    public void cancelAssignment(UUID deliveryId) {
        Delivery delivery = get(deliveryId);
        DispatchAssignment assignment = assignments
                .findTopByDeliveryIdOrderByAssignedAtDesc(deliveryId)
                .orElseThrow(() -> new DomainException("ASSIGNMENT_NOT_FOUND", "No active assignment found", 404));

        AssignmentStatus s = assignment.getStatus();
        if (s != AssignmentStatus.ASSIGNED && s != AssignmentStatus.IN_PROGRESS)
            throw new DomainException("ASSIGNMENT_STATE_CONFLICT", "Assignment cannot be cancelled in current state", 409);

        DeliveryStatus previous = delivery.getStatus();
        assignment.cancel();
        delivery.setStatus(DeliveryStatus.PENDING);
        assignment.getVehicle().setStatus(VehicleStatus.AVAILABLE);

        enqueueStatusChange(delivery, previous, DeliveryStatus.PENDING);
        locationBroadcaster.broadcastDeliveryUpdate(DeliveryResponse.from(delivery));
    }

    /** Mark delivery as IN_PROGRESS. */
    @Transactional
    public DeliveryResponse start(UUID deliveryId) {
        Delivery delivery = get(deliveryId);
        if (delivery.getStatus() != DeliveryStatus.ASSIGNED)
            throw new DomainException("DELIVERY_STATE_CONFLICT", "Delivery must be ASSIGNED to start", 409);

        DispatchAssignment assignment = assignments
                .findTopByDeliveryIdOrderByAssignedAtDesc(deliveryId)
                .orElseThrow(() -> new DomainException("ASSIGNMENT_NOT_FOUND", "No assignment found", 404));
        assignment.startProgress();
        delivery.setStatus(DeliveryStatus.IN_PROGRESS);
        Delivery saved = deliveries.save(delivery);

        enqueueStatusChange(saved, DeliveryStatus.ASSIGNED, DeliveryStatus.IN_PROGRESS);
        DeliveryResponse response = DeliveryResponse.from(saved);
        locationBroadcaster.broadcastDeliveryUpdate(response);
        return response;
    }

    /** Mark delivery as COMPLETED. */
    @Transactional
    public DeliveryResponse complete(UUID deliveryId) {
        Delivery delivery = get(deliveryId);
        if (delivery.getStatus() != DeliveryStatus.IN_PROGRESS)
            throw new DomainException("DELIVERY_STATE_CONFLICT", "Delivery must be IN_PROGRESS to complete", 409);

        DispatchAssignment assignment = assignments
                .findTopByDeliveryIdOrderByAssignedAtDesc(deliveryId)
                .orElseThrow(() -> new DomainException("ASSIGNMENT_NOT_FOUND", "No assignment found", 404));
        assignment.complete();
        assignment.getVehicle().setStatus(VehicleStatus.AVAILABLE);
        delivery.setStatus(DeliveryStatus.COMPLETED);
        Delivery saved = deliveries.save(delivery);

        enqueueStatusChange(saved, DeliveryStatus.IN_PROGRESS, DeliveryStatus.COMPLETED);
        DeliveryResponse response = DeliveryResponse.from(saved);
        locationBroadcaster.broadcastDeliveryUpdate(response);
        return response;
    }

    /** Mark delivery as FAILED. */
    @Transactional
    public DeliveryResponse fail(UUID deliveryId) {
        Delivery delivery = get(deliveryId);
        DeliveryStatus s = delivery.getStatus();
        if (s != DeliveryStatus.ASSIGNED && s != DeliveryStatus.IN_PROGRESS)
            throw new DomainException("DELIVERY_STATE_CONFLICT", "Delivery must be ASSIGNED or IN_PROGRESS to fail", 409);

        DispatchAssignment assignment = assignments
                .findTopByDeliveryIdOrderByAssignedAtDesc(deliveryId)
                .orElseThrow(() -> new DomainException("ASSIGNMENT_NOT_FOUND", "No assignment found", 404));
        assignment.fail();
        assignment.getVehicle().setStatus(VehicleStatus.AVAILABLE);
        delivery.setStatus(DeliveryStatus.FAILED);
        Delivery saved = deliveries.save(delivery);

        enqueueStatusChange(saved, s, DeliveryStatus.FAILED);
        DeliveryResponse response = DeliveryResponse.from(saved);
        locationBroadcaster.broadcastDeliveryUpdate(response);
        return response;
    }

    // ---- helpers ----

    private void enqueueStatusChange(Delivery delivery, DeliveryStatus previous, DeliveryStatus current) {
        outboxService.enqueue(
                "Delivery",
                delivery.getId(),
                "DELIVERY_STATUS_CHANGED",
                KafkaConfig.DISPATCH_TOPIC,
                delivery.getId().toString(),
                new DeliveryStatusChangedPayload(delivery.getId(), delivery.getReference(), previous, current)
        );
    }

    private static String hashAssignRequest(UUID deliveryId, AssignRequest req) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            String raw = deliveryId + ":" + req.vehicleId() + ":" + Objects.toString(req.driverId(), "");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    private static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
