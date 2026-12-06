package com.ord.ordsystem.service;

import com.ord.ordsystem.config.KafkaConfig;
import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.ProcessedEvent;
import com.ord.ordsystem.events.EventEnvelope.TelemetryIngestedPayload;
import com.ord.ordsystem.repository.ProcessedEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

/**
 * Idempotent Kafka consumer for telemetry events.
 * Deduplicates on {@code eventId} via {@code processed_events} and updates
 * Redis GEO + latest telemetry hash. Poison messages are routed to DLQ by {@link KafkaConfig}.
 */
@Component
@ConditionalOnProperty(name = "fleetpulse.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class TelemetryEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(TelemetryEventConsumer.class);

    private final ProcessedEventRepository processedRepo;
    private final RedisGeoService redisGeoService;
    private final ObjectMapper objectMapper;
    private final MetricsConfig metrics;
    private final String consumerGroup;

    public TelemetryEventConsumer(
            ProcessedEventRepository processedRepo,
            RedisGeoService redisGeoService,
            ObjectMapper objectMapper,
            MetricsConfig metrics,
            @Value("${spring.kafka.consumer.group-id:fleetpulse-telemetry-consumers}") String consumerGroup) {
        this.processedRepo = processedRepo;
        this.redisGeoService = redisGeoService;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.consumerGroup = consumerGroup;
    }

    @KafkaListener(
            topics = "${fleetpulse.kafka.topics.telemetry:" + KafkaConfig.TELEMETRY_TOPIC + "}",
            groupId = "${spring.kafka.consumer.group-id:fleetpulse-telemetry-consumers}"
    )
    @Transactional
    public void onTelemetryEvent(String rawMessage) {
        JsonNode root = objectMapper.readTree(rawMessage);
        UUID eventId = UUID.fromString(root.get("eventId").asString());
        String eventType = root.get("eventType").asString();

        if (processedRepo.existsById(eventId)) {
            log.debug("Duplicate telemetry event {} already processed — skipping", eventId);
            return;
        }

        TelemetryIngestedPayload payload = objectMapper.treeToValue(
                root.get("payload"), TelemetryIngestedPayload.class);

        redisGeoService.updateVehicleLocation(
                payload.vehicleId(),
                payload.registrationNo(),
                payload.vehicleType(),
                payload.status(),
                payload.eventTime(),
                payload.latitude(),
                payload.longitude(),
                payload.speedKph(),
                payload.headingDegrees(),
                payload.sequence()
        );

        processedRepo.save(new ProcessedEvent(eventId, consumerGroup, eventType));
    }

    @KafkaListener(
            topics = "${fleetpulse.kafka.topics.telemetry-dlq:" + KafkaConfig.TELEMETRY_DLQ_TOPIC + "}",
            groupId = "fleetpulse-dlq-monitor"
    )
    public void onTelemetryDlq(String rawMessage) {
        metrics.incrementKafkaDlq();
        log.error("Received message on telemetry DLQ: {}", rawMessage);
    }
}
