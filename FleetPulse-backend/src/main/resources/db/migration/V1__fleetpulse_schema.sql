CREATE TABLE vehicles (
    id UUID PRIMARY KEY,
    registration_no VARCHAR(40) NOT NULL UNIQUE,
    vehicle_type VARCHAR(20) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    status VARCHAR(20) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE deliveries (
    id UUID PRIMARY KEY,
    reference VARCHAR(80) NOT NULL UNIQUE,
    priority VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    pickup_latitude DOUBLE PRECISION NOT NULL,
    pickup_longitude DOUBLE PRECISION NOT NULL,
    dropoff_latitude DOUBLE PRECISION NOT NULL,
    dropoff_longitude DOUBLE PRECISION NOT NULL,
    required_vehicle_type VARCHAR(20),
    notes VARCHAR(1000),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE dispatch_assignments (
    id UUID PRIMARY KEY,
    delivery_id UUID NOT NULL REFERENCES deliveries(id),
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    -- driverId is optional for MVP; a Driver entity would live in a separate Driver Service
    driver_id UUID,
    status VARCHAR(20) NOT NULL,
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL,
    ended_at TIMESTAMP WITH TIME ZONE
);

-- Prevents more than one active assignment per vehicle (correctness constraint)
CREATE UNIQUE INDEX uq_vehicle_active_assignment ON dispatch_assignments(vehicle_id)
    WHERE status IN ('ASSIGNED', 'IN_PROGRESS');

-- Prevents more than one active assignment per delivery
CREATE UNIQUE INDEX uq_delivery_active_assignment ON dispatch_assignments(delivery_id)
    WHERE status IN ('ASSIGNED', 'IN_PROGRESS');

CREATE TABLE telemetry_points (
    id UUID PRIMARY KEY,
    vehicle_id UUID NOT NULL REFERENCES vehicles(id),
    event_time TIMESTAMP WITH TIME ZONE NOT NULL,
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    speed_kph DOUBLE PRECISION NOT NULL,
    heading_degrees DOUBLE PRECISION,
    sequence BIGINT NOT NULL,
    UNIQUE (vehicle_id, sequence)
);

-- Efficient latest-location lookup and time-range queries
CREATE INDEX idx_telemetry_vehicle_time ON telemetry_points(vehicle_id, event_time DESC);

-- Efficient delivery listing filtered by status/priority
CREATE INDEX idx_deliveries_status_priority ON deliveries(status, priority, created_at);
