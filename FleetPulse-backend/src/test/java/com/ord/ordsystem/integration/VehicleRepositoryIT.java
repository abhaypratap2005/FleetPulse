package com.ord.ordsystem.integration;

import com.ord.ordsystem.domain.Vehicle;
import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import com.ord.ordsystem.repository.VehicleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.*;

@DisplayName("VehicleRepository — integration tests")
class VehicleRepositoryIT extends AbstractIntegrationTest {

    @Autowired VehicleRepository vehicleRepo;

    @BeforeEach
    void clean() {
        vehicleRepo.deleteAll();
    }

    @Test
    @DisplayName("persists a vehicle and finds it by ID")
    void persistAndFind() {
        Vehicle v = new Vehicle("KA-01-AB-1234", VehicleType.VAN, 500);
        vehicleRepo.save(v);

        var found = vehicleRepo.findById(v.getId());
        assertThat(found).isPresent();
        assertThat(found.get().getRegistrationNo()).isEqualTo("KA-01-AB-1234");
        assertThat(found.get().getStatus()).isEqualTo(VehicleStatus.AVAILABLE);
    }

    @Test
    @DisplayName("enforces unique registration_no constraint")
    void uniqueRegistrationNo() {
        vehicleRepo.save(new Vehicle("DUP-REG-001", VehicleType.BIKE, 50));
        vehicleRepo.save(new Vehicle("DUP-REG-001", VehicleType.TRUCK, 2000));
        // flush is required to trigger the DB constraint
        assertThatThrownBy(() -> vehicleRepo.flush())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("findByStatus returns only vehicles with the given status")
    void findByStatus() {
        Vehicle available = new Vehicle("KA-01-AA-0001", VehicleType.VAN, 300);
        Vehicle assigned  = new Vehicle("KA-01-AA-0002", VehicleType.TRUCK, 1000);
        assigned.setStatus(VehicleStatus.ASSIGNED);
        vehicleRepo.saveAll(List.of(available, assigned));

        List<Vehicle> result = vehicleRepo.findByStatus(VehicleStatus.AVAILABLE);
        assertThat(result).hasSize(1);
        assertThat(result.get(0).getRegistrationNo()).isEqualTo("KA-01-AA-0001");
    }

    @Test
    @DisplayName("existsByRegistrationNo returns true for existing, false for absent")
    void existsByRegistrationNo() {
        vehicleRepo.save(new Vehicle("EXIST-001", VehicleType.BIKE, 50));

        assertThat(vehicleRepo.existsByRegistrationNo("EXIST-001")).isTrue();
        assertThat(vehicleRepo.existsByRegistrationNo("GHOST-999")).isFalse();
    }

    @Test
    @DisplayName("findByStatusAndVehicleType applies both filters")
    void findByStatusAndType() {
        vehicleRepo.save(new Vehicle("F-VAN-001",   VehicleType.VAN,   300));
        vehicleRepo.save(new Vehicle("F-TRUCK-001", VehicleType.TRUCK, 1000));
        vehicleRepo.save(new Vehicle("F-VAN-002",   VehicleType.VAN,   300));

        List<Vehicle> vans = vehicleRepo.findByStatusAndVehicleType(
                VehicleStatus.AVAILABLE, VehicleType.VAN);
        assertThat(vans).hasSize(2);
        assertThat(vans).allMatch(v -> v.getVehicleType() == VehicleType.VAN);
    }
}
