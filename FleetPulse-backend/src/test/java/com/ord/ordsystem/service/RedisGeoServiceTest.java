package com.ord.ordsystem.service;

import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.core.GeoOperations;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RedisGeoService — unit tests")
class RedisGeoServiceTest {

    @Mock StringRedisTemplate redis;
    @Mock GeoOperations<String, String> geoOps;
    @Mock HashOperations<String, Object, Object> hashOps;

    private RedisGeoService service;

    @BeforeEach
    void setup() {
        service = new RedisGeoService(redis, true);
    }

    @Test
    @DisplayName("updateVehicleLocation skips stale/older sequence")
    void update_skipsStaleSequence() {
        UUID id = UUID.randomUUID();
        when(redis.opsForHash()).thenReturn(hashOps);
        when(hashOps.get(RedisGeoService.LATEST_HASH_PREFIX + id, "sequence")).thenReturn("10");

        boolean updated = service.updateVehicleLocation(
                id, "KA-01-01", VehicleType.VAN, VehicleStatus.AVAILABLE,
                OffsetDateTime.now(), 12.97, 77.59, 25.0, 90.0, 9L);

        assertThat(updated).isFalse();
        verify(redis, never()).opsForGeo();
    }

    @Test
    @DisplayName("updateVehicleLocation updates GEO and hash for newer sequence")
    void update_appliesNewerSequence() {
        UUID id = UUID.randomUUID();
        when(redis.opsForHash()).thenReturn(hashOps);
        when(redis.opsForGeo()).thenReturn(geoOps);
        when(hashOps.get(RedisGeoService.LATEST_HASH_PREFIX + id, "sequence")).thenReturn("5");

        boolean updated = service.updateVehicleLocation(
                id, "KA-01-01", VehicleType.VAN, VehicleStatus.AVAILABLE,
                OffsetDateTime.now(), 12.97, 77.59, 25.0, 90.0, 6L);

        assertThat(updated).isTrue();
        verify(geoOps).add(eq(RedisGeoService.GEO_KEY), eq(new Point(77.59, 12.97)), eq(id.toString()));
        verify(hashOps).putAll(eq(RedisGeoService.LATEST_HASH_PREFIX + id), anyMap());
    }

    @Test
    @DisplayName("findNearby converts Redis km distances to meters")
    void findNearby_convertsKmToMeters() {
        UUID id = UUID.randomUUID();
        when(redis.opsForGeo()).thenReturn(geoOps);
        GeoResult<GeoLocation<String>> entry = new GeoResult<>(
                new GeoLocation<>(id.toString(), new Point(77.59, 12.97)),
                new Distance(0.412, Metrics.KILOMETERS));
        when(geoOps.search(eq(RedisGeoService.GEO_KEY), any(), any(Distance.class), any()))
                .thenReturn(new GeoResults<>(List.of(entry)));

        var candidates = service.findNearby(12.97, 77.59, 5000, 10);

        assertThat(candidates).hasSize(1);
        assertThat(candidates.get(0).vehicleId()).isEqualTo(id);
        assertThat(candidates.get(0).distanceMeters()).isCloseTo(412.0, within(0.1));
    }
}
