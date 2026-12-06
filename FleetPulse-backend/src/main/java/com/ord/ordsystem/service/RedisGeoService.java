package com.ord.ordsystem.service;

import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;

import java.time.OffsetDateTime;
import java.util.*;

/**
 * Manages the Redis GEO spatial index ({@code fleetpulse:geo:vehicles}) and per-vehicle
 * latest telemetry hash ({@code fleetpulse:vehicle:latest:{vehicleId}}).
 * <p>
 * Updates are idempotent on monotonic {@code sequence} so duplicate or out-of-order
 * Kafka deliveries never regress vehicle state.
 */
@Service
public class RedisGeoService {

    private static final Logger log = LoggerFactory.getLogger(RedisGeoService.class);
    public static final String GEO_KEY = "fleetpulse:geo:vehicles";
    public static final String LATEST_HASH_PREFIX = "fleetpulse:vehicle:latest:";

    private final StringRedisTemplate redis;
    private final boolean enabled;

    public RedisGeoService(
            StringRedisTemplate redis,
            @Value("${fleetpulse.redis.enabled:true}") boolean enabled) {
        this.redis = redis;
        this.enabled = enabled;
    }

    public record GeoCandidate(UUID vehicleId, double distanceMeters) {}

    /**
     * Idempotently update vehicle position in Redis GEO and latest-state hash.
     * No-op if stored sequence is already >= incoming sequence.
     */
    public boolean updateVehicleLocation(
            UUID vehicleId,
            String registrationNo,
            VehicleType vehicleType,
            VehicleStatus status,
            OffsetDateTime eventTime,
            double latitude,
            double longitude,
            double speedKph,
            Double headingDegrees,
            long sequence) {
        if (!enabled) {
            return false;
        }
        String hashKey = LATEST_HASH_PREFIX + vehicleId;
        try {
            Object existingSeq = redis.opsForHash().get(hashKey, "sequence");
            if (existingSeq != null) {
                long currentSeq = Long.parseLong(existingSeq.toString());
                if (sequence <= currentSeq) {
                    log.debug("Skipping stale/duplicate Redis GEO update for vehicle {} (seq {} <= {})",
                            vehicleId, sequence, currentSeq);
                    return false;
                }
            }

            // Redis GEO Point takes (longitude, latitude)
            redis.opsForGeo().add(GEO_KEY, new Point(longitude, latitude), vehicleId.toString());

            Map<String, String> fields = new LinkedHashMap<>();
            fields.put("vehicleId", vehicleId.toString());
            fields.put("registrationNo", registrationNo);
            fields.put("vehicleType", vehicleType.name());
            fields.put("status", status.name());
            fields.put("eventTime", eventTime.toString());
            fields.put("latitude", Double.toString(latitude));
            fields.put("longitude", Double.toString(longitude));
            fields.put("speedKph", Double.toString(speedKph));
            fields.put("headingDegrees", headingDegrees != null ? Double.toString(headingDegrees) : "");
            fields.put("sequence", Long.toString(sequence));
            redis.opsForHash().putAll(hashKey, fields);
            return true;
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable during GEO update for vehicle {}: {}", vehicleId, ex.getMessage());
            return false;
        }
    }

    /**
     * Query Redis GEO for vehicles within {@code radiusMeters} of pickup coordinates,
     * sorted nearest-first up to {@code limit}.
     */
    public List<GeoCandidate> findNearby(double latitude, double longitude, int radiusMeters, int limit) {
        if (!enabled) {
            return List.of();
        }
        try {
            GeoSearchCommandArgs args = GeoSearchCommandArgs.newGeoSearchArgs()
                    .includeDistance()
                    .sortAscending()
                    .limit(limit);

            GeoResults<GeoLocation<String>> results = redis.opsForGeo().search(
                    GEO_KEY,
                    GeoReference.fromCoordinate(longitude, latitude),
                    new Distance(radiusMeters / 1000.0, Metrics.KILOMETERS),
                    args
            );
            if (results == null) {
                return List.of();
            }

            List<GeoCandidate> candidates = new ArrayList<>();
            results.forEach(r -> {
                String member = r.getContent().getName();
                double distMeters = r.getDistance() != null ? r.getDistance().getValue() * 1000.0 : 0.0;
                try {
                    candidates.add(new GeoCandidate(UUID.fromString(member), distMeters));
                } catch (IllegalArgumentException ignored) {
                    // ignore malformed GEO member keys
                }
            });
            return candidates;
        } catch (DataAccessException ex) {
            log.warn("Redis unavailable during GEOSEARCH, falling back to DB: {}", ex.getMessage());
            return List.of();
        }
    }

    public boolean isEnabled() {
        return enabled;
    }
}
