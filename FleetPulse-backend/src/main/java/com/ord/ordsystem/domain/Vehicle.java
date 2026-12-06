package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "vehicles")
public class Vehicle {
    @Id private UUID id;
    @Column(name = "registration_no", nullable = false, unique = true) private String registrationNo;
    @Enumerated(EnumType.STRING) @Column(name = "vehicle_type", nullable = false) private VehicleType vehicleType;
    @Column(nullable = false) private int capacity;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private VehicleStatus status;
    @Version private long version;
    @Column(nullable = false) private OffsetDateTime createdAt;
    @Column(nullable = false) private OffsetDateTime updatedAt;
    protected Vehicle() {}
    public Vehicle(String registrationNo, VehicleType vehicleType, int capacity) {
        this.id = UUID.randomUUID(); this.registrationNo = registrationNo; this.vehicleType = vehicleType;
        this.capacity = capacity; this.status = VehicleStatus.AVAILABLE; this.createdAt = OffsetDateTime.now(); this.updatedAt = createdAt;
    }
    @PreUpdate void touch() { updatedAt = OffsetDateTime.now(); }
    public UUID getId() { return id; }
    public String getRegistrationNo() { return registrationNo; }
    public VehicleType getVehicleType() { return vehicleType; }
    public int getCapacity() { return capacity; }
    public VehicleStatus getStatus() { return status; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    public void setStatus(VehicleStatus status) { this.status = status; }
    /** Update mutable fields; only fleet manager role may call */
    public void update(VehicleStatus newStatus, VehicleType newType, Integer newCapacity) {
        if (newStatus != null) this.status = newStatus;
        if (newType != null) this.vehicleType = newType;
        if (newCapacity != null) this.capacity = newCapacity;
    }
}
