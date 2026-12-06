package com.ord.ordsystem.integration;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.DeliveryRepository;
import com.ord.ordsystem.repository.AssignmentRepository;
import com.ord.ordsystem.repository.VehicleRepository;
import com.ord.ordsystem.service.DeliveryService;
import com.ord.ordsystem.service.DomainException;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;

/**
 * Must-have correctness test from §16:
 * "Send 50 concurrent assignment requests for one vehicle; assert at most one active assignment."
 *
 * We use 10 threads here (a real Testcontainers PG with connection pool limits);
 * the unique partial index on dispatch_assignments guarantees correctness at DB level.
 */
@DisplayName("AssignmentConcurrencyIT — dispatch correctness under concurrency")
class AssignmentConcurrencyIT extends AbstractIntegrationTest {

    @Autowired DeliveryService   deliveryService;
    @Autowired VehicleRepository vehicleRepo;
    @Autowired DeliveryRepository deliveryRepo;
    @Autowired AssignmentRepository assignmentRepo;

    @BeforeEach
    void clean() {
        assignmentRepo.deleteAll();
        deliveryRepo.deleteAll();
        vehicleRepo.deleteAll();
    }

    @Test
    @DisplayName("concurrent assign: exactly one succeeds, rest get 409 conflict")
    void concurrentAssign_exactlyOneSucceeds() throws InterruptedException {
        // Arrange: one vehicle, ten deliveries, ten threads each trying to assign the same vehicle
        Vehicle vehicle = vehicleRepo.save(new Vehicle("CONCUR-001", VehicleType.VAN, 500));

        int threadCount = 10;
        List<Delivery> deliveries = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            deliveries.add(deliveryRepo.save(
                    new Delivery("CONC-REF-" + i, DeliveryPriority.NORMAL,
                            12.97, 77.59, 12.98, 77.60, null, null)));
        }

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CyclicBarrier barrier = new CyclicBarrier(threadCount); // start all threads simultaneously
        AtomicInteger successCount  = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threadCount; i++) {
            final UUID deliveryId = deliveries.get(i).getId();
            final UUID vehicleId  = vehicle.getId();
            futures.add(pool.submit(() -> {
                try {
                    barrier.await(10, TimeUnit.SECONDS);
                    deliveryService.assign(deliveryId, new AssignRequest(vehicleId, null));
                    successCount.incrementAndGet();
                } catch (DomainException e) {
                    if (e.getStatus() == 409) conflictCount.incrementAndGet();
                } catch (Exception ignored) {
                    // barrier / thread exceptions — not a test concern
                }
                return null;
            }));
        }

        pool.shutdown();
        pool.awaitTermination(30, TimeUnit.SECONDS);

        // Assert: exactly 1 succeeded, the rest were rejected with 409
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(threadCount - 1);

        // Confirm DB state: exactly one ASSIGNED row for the vehicle
        long activeAssignments = assignmentRepo.findAll().stream()
                .filter(a -> a.getStatus() == AssignmentStatus.ASSIGNED
                          || a.getStatus() == AssignmentStatus.IN_PROGRESS)
                .count();
        assertThat(activeAssignments).isEqualTo(1);
    }
}
