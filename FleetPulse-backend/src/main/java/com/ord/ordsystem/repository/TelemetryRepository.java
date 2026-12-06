package com.ord.ordsystem.repository;

import com.ord.ordsystem.domain.TelemetryPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TelemetryRepository extends JpaRepository<TelemetryPoint, UUID> {

    Optional<TelemetryPoint> findTopByVehicleIdOrderBySequenceDesc(UUID vehicleId);

    /** Time-range history query, ordered by event time (newest first). */
    @Query("SELECT t FROM TelemetryPoint t WHERE t.vehicle.id = :vehicleId " +
           "AND t.eventTime >= :from AND t.eventTime <= :to ORDER BY t.eventTime DESC")
    List<TelemetryPoint> findByVehicleIdAndEventTimeBetween(
            @Param("vehicleId") UUID vehicleId,
            @Param("from")      OffsetDateTime from,
            @Param("to")        OffsetDateTime to);

    /** Count of vehicles that have at least one telemetry point since the cutoff. */
    @Query("SELECT COUNT(DISTINCT t.vehicle.id) FROM TelemetryPoint t WHERE t.eventTime >= :since")
    long countDistinctVehiclesSince(@Param("since") OffsetDateTime since);

    /** Count of distinct vehicles with any telemetry at all. */
    @Query("SELECT COUNT(DISTINCT t.vehicle.id) FROM TelemetryPoint t")
    long countDistinctVehicles();

    /** Latest telemetry point per vehicle for initial live map snapshot. */
    @Query("SELECT t FROM TelemetryPoint t JOIN FETCH t.vehicle v " +
           "WHERE t.sequence = (SELECT MAX(t2.sequence) FROM TelemetryPoint t2 WHERE t2.vehicle.id = v.id)")
    List<TelemetryPoint> findLatestPerVehicle();
}
