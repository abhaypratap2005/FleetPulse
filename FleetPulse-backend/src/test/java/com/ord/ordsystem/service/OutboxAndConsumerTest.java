package com.ord.ordsystem.service;

import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.OutboxEvent;
import com.ord.ordsystem.domain.OutboxStatus;
import com.ord.ordsystem.domain.ProcessedEvent;
import com.ord.ordsystem.domain.VehicleStatus;
import com.ord.ordsystem.domain.VehicleType;
import com.ord.ordsystem.events.EventEnvelope;
import com.ord.ordsystem.events.EventEnvelope.TelemetryIngestedPayload;
import com.ord.ordsystem.repository.OutboxEventRepository;
import com.ord.ordsystem.repository.ProcessedEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxRelay & TelemetryEventConsumer — unit tests")
class OutboxAndConsumerTest {

    @Mock OutboxEventRepository outboxRepo;
    @Mock ProcessedEventRepository processedRepo;
    @Mock KafkaTemplate<String, String> kafkaTemplate;
    @Mock RedisGeoService redisGeoService;

    private ObjectMapper objectMapper;
    private MetricsConfig metrics;

    @BeforeEach
    void setup() {
        objectMapper = JsonMapper.builder().build();
        metrics = new MetricsConfig(new SimpleMeterRegistry());
    }

    @Test
    @DisplayName("OutboxRelay publishes PENDING event and marks PUBLISHED")
    void outboxRelay_publishesAndMarksPublished() {
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), "Vehicle", UUID.randomUUID(), "TELEMETRY_INGESTED",
                "fleetpulse.telemetry.events", "key-1", "{\"ok\":true}");
        when(outboxRepo.findByStatusOrderByCreatedAtAsc(eq(OutboxStatus.PENDING), any()))
                .thenReturn(List.of(event));
        CompletableFuture<SendResult<String, String>> future = CompletableFuture.completedFuture(null);
        when(kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload()))
                .thenReturn(future);

        OutboxRelay relay = new OutboxRelay(outboxRepo, kafkaTemplate, metrics, 50);
        relay.relayPendingEvents();

        assertThat(event.getStatus()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(event.getPublishedAt()).isNotNull();
        verify(outboxRepo).save(event);
    }

    @Test
    @DisplayName("OutboxRelay records retry failure and marks FAILED after 5 attempts")
    void outboxRelay_failureIncrementsRetryAndMarksFailed() {
        OutboxEvent event = new OutboxEvent(
                UUID.randomUUID(), "Vehicle", UUID.randomUUID(), "TELEMETRY_INGESTED",
                "fleetpulse.telemetry.events", "key-1", "{\"ok\":true}");
        when(outboxRepo.findByStatusOrderByCreatedAtAsc(eq(OutboxStatus.PENDING), any()))
                .thenReturn(List.of(event));
        CompletableFuture<SendResult<String, String>> failedFuture = new CompletableFuture<>();
        failedFuture.completeExceptionally(new RuntimeException("broker down"));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failedFuture);

        OutboxRelay relay = new OutboxRelay(outboxRepo, kafkaTemplate, metrics, 50);
        for (int i = 0; i < 5; i++) {
            relay.relayPendingEvents();
        }

        assertThat(event.getRetryCount()).isEqualTo(5);
        assertThat(event.getStatus()).isEqualTo(OutboxStatus.FAILED);
    }

    @Test
    @DisplayName("TelemetryEventConsumer processes new event once and deduplicates replay")
    void consumer_deduplicatesByEventId() {
        UUID eventId = UUID.randomUUID();
        UUID vehicleId = UUID.randomUUID();
        TelemetryIngestedPayload payload = new TelemetryIngestedPayload(
                vehicleId, "KA-01-FP-100", VehicleType.VAN, VehicleStatus.AVAILABLE,
                OffsetDateTime.now(), 12.9716, 77.5946, 42.0, 90.0, 10L);
        String json = objectMapper.writeValueAsString(
                EventEnvelope.v1(eventId, "TELEMETRY_INGESTED", vehicleId, payload));

        TelemetryEventConsumer consumer = new TelemetryEventConsumer(
                processedRepo, redisGeoService, objectMapper, metrics, "fleetpulse-test");

        when(processedRepo.existsById(eventId)).thenReturn(false).thenReturn(true);

        consumer.onTelemetryEvent(json);
        consumer.onTelemetryEvent(json);

        verify(redisGeoService, times(1)).updateVehicleLocation(
                eq(vehicleId), eq("KA-01-FP-100"), eq(VehicleType.VAN), eq(VehicleStatus.AVAILABLE),
                any(), eq(12.9716), eq(77.5946), eq(42.0), eq(90.0), eq(10L));
        verify(processedRepo, times(1)).save(any(ProcessedEvent.class));
    }
}
