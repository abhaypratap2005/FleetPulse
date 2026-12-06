package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "deliveries")
public class Delivery {
    @Id private UUID id;
    @Column(nullable = false, unique = true) private String reference;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private DeliveryPriority priority;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private DeliveryStatus status;
    @Column(nullable = false) private double pickupLatitude;
    @Column(nullable = false) private double pickupLongitude;
    @Column(nullable = false) private double dropoffLatitude;
    @Column(nullable = false) private double dropoffLongitude;
    @Enumerated(EnumType.STRING) @Column(name = "required_vehicle_type") private VehicleType requiredVehicleType;
    private String notes;
    @Version private long version;
    @Column(nullable = false) private OffsetDateTime createdAt;
    @Column(nullable = false) private OffsetDateTime updatedAt;
    protected Delivery() {}
    public Delivery(String reference, DeliveryPriority priority, double pickupLatitude, double pickupLongitude,
                    double dropoffLatitude, double dropoffLongitude, VehicleType requiredVehicleType, String notes) {
        this.id = UUID.randomUUID(); this.reference = reference; this.priority = priority; this.status = DeliveryStatus.PENDING;
        this.pickupLatitude = pickupLatitude; this.pickupLongitude = pickupLongitude;
        this.dropoffLatitude = dropoffLatitude; this.dropoffLongitude = dropoffLongitude;
        this.requiredVehicleType = requiredVehicleType; this.notes = notes;
        this.createdAt = OffsetDateTime.now(); this.updatedAt = createdAt;
    }
    @PreUpdate void touch() { updatedAt = OffsetDateTime.now(); }
    public UUID getId() { return id; }
    public String getReference() { return reference; }
    public DeliveryPriority getPriority() { return priority; }
    public DeliveryStatus getStatus() { return status; }
    public void setStatus(DeliveryStatus status) { this.status = status; }
    public double getPickupLatitude() { return pickupLatitude; }
    public double getPickupLongitude() { return pickupLongitude; }
    public double getDropoffLatitude() { return dropoffLatitude; }
    public double getDropoffLongitude() { return dropoffLongitude; }
    public VehicleType getRequiredVehicleType() { return requiredVehicleType; }
    public String getNotes() { return notes; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
    /** Update mutable fields while delivery is PENDING */
    public void update(DeliveryPriority newPriority, String newNotes) {
        if (newPriority != null) this.priority = newPriority;
        if (newNotes != null) this.notes = newNotes;
    }
}
