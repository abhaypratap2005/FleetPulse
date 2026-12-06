package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "dispatch_assignments")
public class DispatchAssignment {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "delivery_id") private Delivery delivery;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "vehicle_id") private Vehicle vehicle;
    /** Optional: will be populated when a driver is part of the assignment */
    @Column(name = "driver_id") private UUID driverId;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private AssignmentStatus status;
    @Column(nullable = false) private OffsetDateTime assignedAt;
    private OffsetDateTime endedAt;

    protected DispatchAssignment() {}

    public DispatchAssignment(Delivery delivery, Vehicle vehicle, UUID driverId) {
        this.id = UUID.randomUUID();
        this.delivery = delivery;
        this.vehicle = vehicle;
        this.driverId = driverId;
        this.status = AssignmentStatus.ASSIGNED;
        this.assignedAt = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public Delivery getDelivery() { return delivery; }
    public Vehicle getVehicle() { return vehicle; }
    public UUID getDriverId() { return driverId; }
    public AssignmentStatus getStatus() { return status; }
    public OffsetDateTime getAssignedAt() { return assignedAt; }
    public OffsetDateTime getEndedAt() { return endedAt; }

    public void cancel() {
        this.status = AssignmentStatus.CANCELLED;
        this.endedAt = OffsetDateTime.now();
    }
    public void complete() {
        this.status = AssignmentStatus.COMPLETED;
        this.endedAt = OffsetDateTime.now();
    }
    public void fail() {
        this.status = AssignmentStatus.FAILED;
        this.endedAt = OffsetDateTime.now();
    }
    public void startProgress() {
        this.status = AssignmentStatus.IN_PROGRESS;
    }
}
