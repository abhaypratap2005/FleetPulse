package com.ord.ordsystem.integration;

import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.TelemetryRepository;
import com.ord.ordsystem.repository.VehicleRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;

@DisplayName("TelemetryRepository — integration tests")
class TelemetryRepositoryIT extends AbstractIntegrationTest {

    @Autowired TelemetryRepository telemetryRepo;
    @Autowired VehicleRepository   vehicleRepo;

    private Vehicle vehicle;

    @BeforeEach
    void setup() {
        telemetryRepo.deleteAll();
        vehicleRepo.deleteAll();
        vehicle = vehicleRepo.save(new Vehicle("TEL-TEST-001", VehicleType.VAN, 300));
    }

    private TelemetryPoint point(long seq, OffsetDateTime time) {
        return new TelemetryPoint(vehicle, time, 12.9716, 77.5946, 30.0, 90.0, seq);
    }

    @Test
    @DisplayName("findTopByVehicleId returns the highest sequence point")
    void findTop_returnsHighestSequence() {
        OffsetDateTime base = OffsetDateTime.now().minusMinutes(5);
        telemetryRepo.saveAll(List.of(
                point(1, base),
                point(3, base.plusSeconds(20)),
                point(2, base.plusSeconds(10))
        ));

        Optional<TelemetryPoint> top = telemetryRepo.findTopByVehicleIdOrderBySequenceDesc(vehicle.getId());
        assertThat(top).isPresent();
        assertThat(top.get().getSequence()).isEqualTo(3);
    }

    @Test
    @DisplayName("unique (vehicle_id, sequence) constraint is enforced")
    void duplicateSequence_throwsConstraintViolation() {
        OffsetDateTime now = OffsetDateTime.now();
        telemetryRepo.save(point(5, now));
        telemetryRepo.save(point(5, now.plusSeconds(1)));
        assertThatThrownBy(() -> telemetryRepo.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("findByVehicleIdAndEventTimeBetween returns points within range")
    void historyRange() {
        OffsetDateTime base = OffsetDateTime.now().minusHours(1);
        telemetryRepo.saveAll(List.of(
                point(1, base),
                point(2, base.plusMinutes(10)),
                point(3, base.plusMinutes(20)),
                point(4, base.plusMinutes(90)) // outside range
        ));

        List<TelemetryPoint> result = telemetryRepo.findByVehicleIdAndEventTimeBetween(
                vehicle.getId(), base.minusSeconds(1), base.plusMinutes(25));
        assertThat(result).hasSize(3);
        // Ordered newest-first
        assertThat(result.get(0).getSequence()).isEqualTo(3);
    }

    @Test
    @DisplayName("countDistinctVehiclesSince counts only vehicles with fresh telemetry")
    void freshnessCount() {
        OffsetDateTime now = OffsetDateTime.now();
        // One fresh point
        telemetryRepo.save(point(1, now.minusSeconds(60)));
        // One stale point (> 2 minutes ago)
        Vehicle staleVehicle = vehicleRepo.save(new Vehicle("TEL-STALE-001", VehicleType.BIKE, 50));
        telemetryRepo.save(new TelemetryPoint(staleVehicle, now.minusMinutes(10), 13.0, 77.5, 10.0, null, 1));

        long fresh = telemetryRepo.countDistinctVehiclesSince(now.minusSeconds(120));
        assertThat(fresh).isEqualTo(1);

        long total = telemetryRepo.countDistinctVehicles();
        assertThat(total).isEqualTo(2);
    }
}
