package com.ord.ordsystem.service;

import com.ord.ordsystem.api.ApiModels.*;
import com.ord.ordsystem.domain.*;
import com.ord.ordsystem.repository.VehicleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class VehicleService {

    private final VehicleRepository repository;

    public VehicleService(VehicleRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Vehicle create(CreateVehicleRequest request) {
        if (repository.existsByRegistrationNo(request.registrationNo()))
            throw new DomainException("VEHICLE_EXISTS", "Registration number is already registered", 409);
        return repository.save(new Vehicle(request.registrationNo(), request.vehicleType(), request.capacity()));
    }

    @Transactional(readOnly = true)
    public Vehicle get(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new DomainException("VEHICLE_NOT_FOUND", "Vehicle was not found", 404));
    }

    /** List vehicles with optional filters per doc: status and vehicleType */
    @Transactional(readOnly = true)
    public List<Vehicle> list(VehicleStatus status, VehicleType vehicleType) {
        if (status != null && vehicleType != null) return repository.findByStatusAndVehicleType(status, vehicleType);
        if (status != null) return repository.findByStatus(status);
        if (vehicleType != null) return repository.findByVehicleType(vehicleType);
        return repository.findAll();
    }

    /** Update vehicle capability or status (FLEET_MANAGER role) */
    @Transactional
    public Vehicle update(UUID id, UpdateVehicleRequest request) {
        Vehicle vehicle = get(id);
        vehicle.update(request.status(), request.vehicleType(), request.capacity());
        return repository.save(vehicle);
    }
}
