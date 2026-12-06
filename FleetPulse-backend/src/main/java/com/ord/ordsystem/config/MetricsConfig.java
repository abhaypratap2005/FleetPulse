package com.ord.ordsystem.config;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * Centralizes custom FleetPulse Micrometer business & pipeline metrics
 * exposed via {@code /actuator/prometheus}.
 */
@Component
public class MetricsConfig {

    public static final String TELEMETRY_INGEST_TOTAL = "fleetpulse_telemetry_ingest_total";
    public static final String DISPATCH_ATTEMPTS_TOTAL = "fleetpulse_dispatch_attempts_total";
    public static final String OUTBOX_PUBLISHED_TOTAL = "fleetpulse_outbox_published_total";
    public static final String KAFKA_DLQ_TOTAL = "fleetpulse_kafka_dlq_total";
    public static final String WEBSOCKET_BROADCAST_TOTAL = "fleetpulse_websocket_broadcast_total";

    private final MeterRegistry registry;
    private final Counter telemetryIngestCounter;
    private final Counter outboxPublishedCounter;
    private final Counter kafkaDlqCounter;
    private final Counter websocketBroadcastCounter;

    public MetricsConfig(MeterRegistry registry) {
        this.registry = registry;
        this.telemetryIngestCounter = Counter.builder(TELEMETRY_INGEST_TOTAL)
                .description("Total telemetry location points ingested")
                .register(registry);
        this.outboxPublishedCounter = Counter.builder(OUTBOX_PUBLISHED_TOTAL)
                .description("Total outbox events relayed to Kafka")
                .register(registry);
        this.kafkaDlqCounter = Counter.builder(KAFKA_DLQ_TOTAL)
                .description("Total messages routed to Kafka Dead Letter Queues")
                .register(registry);
        this.websocketBroadcastCounter = Counter.builder(WEBSOCKET_BROADCAST_TOTAL)
                .description("Total real-time updates broadcast over WebSocket")
                .register(registry);

        // Pre-register dispatch outcome counters so dashboards have zero-valued series from startup
        dispatchAttempt("success");
        dispatchAttempt("conflict");
        dispatchAttempt("error");
    }

    public void incrementTelemetryIngest() {
        telemetryIngestCounter.increment();
    }

    public void incrementDispatchAttempt(String outcome) {
        dispatchAttempt(outcome).increment();
    }

    public void incrementOutboxPublished() {
        outboxPublishedCounter.increment();
    }

    public void incrementKafkaDlq() {
        kafkaDlqCounter.increment();
    }

    public void incrementWebsocketBroadcast() {
        websocketBroadcastCounter.increment();
    }

    private Counter dispatchAttempt(String outcome) {
        return Counter.builder(DISPATCH_ATTEMPTS_TOTAL)
                .description("Total delivery dispatch assignment attempts by outcome")
                .tag("outcome", outcome)
                .register(registry);
    }
}
