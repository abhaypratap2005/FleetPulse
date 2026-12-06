package com.ord.ordsystem.service;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.*;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("DeliveryService — Idempotency-Key unit tests")
class DeliveryServiceIdempotencyTest {

    @Mock DeliveryRepository deliveries;
    @Mock VehicleRepository vehicles;
    @Mock AssignmentRepository assignments;
    @Mock TelemetryRepository telemetry;
    @Mock IdempotencyRecordRepository idempotencyRepo;
    @Mock RedisGeoService redisGeoService;
    @Mock OutboxService outboxService;
    @Mock LocationBroadcaster locationBroadcaster;

    private ObjectMapper objectMapper;
    private DeliveryService service;

    @BeforeEach
    void setup() {
        objectMapper = JsonMapper.builder().build();
        service = new DeliveryService(
                deliveries, vehicles, assignments, telemetry, idempotencyRepo,
                redisGeoService, outboxService, locationBroadcaster,
                new MetricsConfig(new SimpleMeterRegistry()), objectMapper);
    }

    @Test
    @DisplayName("assign replays stored AssignmentResponse when same Idempotency-Key and payload are sent")
    void assign_replaysStoredResponse() {
        Delivery delivery = new Delivery("ORD-IDEM-1", DeliveryPriority.NORMAL, 12.97, 77.59, 12.98, 77.60, null, null);
        Vehicle vehicle = new Vehicle("KA-01-IDEM-1", VehicleType.VAN, 500);
        AssignRequest req = new AssignRequest(vehicle.getId(), null);

        when(idempotencyRepo.findById("key-1")).thenReturn(Optional.empty());
        when(deliveries.findById(delivery.getId())).thenReturn(Optional.of(delivery));
        when(vehicles.findByIdForUpdate(vehicle.getId())).thenReturn(Optional.of(vehicle));
        when(assignments.existsByVehicleIdAndStatusIn(eq(vehicle.getId()), anyList())).thenReturn(false);
        when(assignments.save(any(DispatchAssignment.class))).thenAnswer(inv -> inv.getArgument(0));
        when(idempotencyRepo.save(any(IdempotencyRecord.class))).thenAnswer(inv -> inv.getArgument(0));

        AssignmentResponse first = service.assign(delivery.getId(), req, "key-1");

        IdempotencyRecord stored = new IdempotencyRecord(
                "key-1",
                org.mockito.Mockito.mockingDetails(idempotencyRepo).getInvocations().stream()
                        .filter(i -> i.getMethod().getName().equals("save"))
                        .map(i -> ((IdempotencyRecord) i.getArgument(0)).getRequestHash())
                        .findFirst().orElseThrow(),
                objectMapper.writeValueAsString(first));
        when(idempotencyRepo.findById("key-1")).thenReturn(Optional.of(stored));

        AssignmentResponse replay = service.assign(delivery.getId(), req, "key-1");

        assertThat(replay).isEqualTo(first);
        verify(assignments, times(1)).save(any());
    }

    @Test
    @DisplayName("assign throws 409 IDEMPOTENCY_KEY_CONFLICT when same key is reused with different payload")
    void assign_conflictingPayload_throws409() {
        UUID deliveryId = UUID.randomUUID();
        AssignRequest otherReq = new AssignRequest(UUID.randomUUID(), null);
        IdempotencyRecord stored = new IdempotencyRecord("key-2", "different-hash", "{}");
        when(idempotencyRepo.findById("key-2")).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.assign(deliveryId, otherReq, "key-2"))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(((DomainException) e).getStatus()).isEqualTo(409));
    }
}
