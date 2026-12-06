package com.ord.ordsystem.service;

import com.ord.ordsystem.config.MetricsConfig;
import com.ord.ordsystem.domain.OutboxEvent;
import com.ord.ordsystem.domain.OutboxStatus;
import com.ord.ordsystem.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Scheduled transactional outbox relay that polls {@code event_outbox} for {@code PENDING}
 * events and publishes them reliably to Kafka.
 */
@Component
@ConditionalOnProperty(name = "fleetpulse.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private static final int MAX_RETRIES = 5;

    private final OutboxEventRepository outboxRepo;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final MetricsConfig metrics;
    private final int batchSize;

    public OutboxRelay(
            OutboxEventRepository outboxRepo,
            KafkaTemplate<String, String> kafkaTemplate,
            MetricsConfig metrics,
            @Value("${fleetpulse.outbox.batch-size:50}") int batchSize) {
        this.outboxRepo = outboxRepo;
        this.kafkaTemplate = kafkaTemplate;
        this.metrics = metrics;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${fleetpulse.outbox.poll-ms:1000}")
    @Transactional
    public void relayPendingEvents() {
        List<OutboxEvent> pending = outboxRepo.findByStatusOrderByCreatedAtAsc(
                OutboxStatus.PENDING, PageRequest.of(0, batchSize));
        if (pending.isEmpty()) {
            return;
        }

        for (OutboxEvent event : pending) {
            try {
                kafkaTemplate.send(event.getTopic(), event.getPartitionKey(), event.getPayload())
                        .get(5, TimeUnit.SECONDS);
                event.markPublished();
                metrics.incrementOutboxPublished();
            } catch (Exception ex) {
                log.warn("Outbox publish failed for event {} (attempt {}): {}",
                        event.getId(), event.getRetryCount() + 1, ex.getMessage());
                event.recordFailure(ex.getMessage(), MAX_RETRIES);
            }
            outboxRepo.save(event);
        }
    }
}
