package com.ord.ordsystem.domain;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "telemetry_points")
public class TelemetryPoint {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "vehicle_id") private Vehicle vehicle;
    @Column(nullable = false) private OffsetDateTime eventTime;
    @Column(nullable = false) private double latitude;
    @Column(nullable = false) private double longitude;
    @Column(nullable = false) private double speedKph;
    private Double headingDegrees;
    @Column(nullable = false) private long sequence;
    protected TelemetryPoint() {}
    public TelemetryPoint(Vehicle vehicle, OffsetDateTime eventTime, double latitude, double longitude,
                          double speedKph, Double headingDegrees, long sequence) {
        this.id = UUID.randomUUID(); this.vehicle = vehicle; this.eventTime = eventTime; this.latitude = latitude;
        this.longitude = longitude; this.speedKph = speedKph; this.headingDegrees = headingDegrees; this.sequence = sequence;
    }
    public UUID getId() { return id; }
    public Vehicle getVehicle() { return vehicle; }
    public OffsetDateTime getEventTime() { return eventTime; }
    public double getLatitude() { return latitude; }
    public double getLongitude() { return longitude; }
    public double getSpeedKph() { return speedKph; }
    public Double getHeadingDegrees() { return headingDegrees; }
    public long getSequence() { return sequence; }
}
