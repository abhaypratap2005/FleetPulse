package com.ord.ordsystem.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Configures Kafka topics and Dead Letter Queue (DLQ) error handling.
 * Failed consumer records are retried 3 times (1s interval) and then routed
 * to {@code <topic>.dlq}.
 */
@Configuration
@ConditionalOnProperty(name = "fleetpulse.kafka.enabled", havingValue = "true", matchIfMissing = true)
public class KafkaConfig {

    private static final Logger log = LoggerFactory.getLogger(KafkaConfig.class);

    public static final String TELEMETRY_TOPIC = "fleetpulse.telemetry.events";
    public static final String TELEMETRY_DLQ_TOPIC = "fleetpulse.telemetry.events.dlq";
    public static final String DISPATCH_TOPIC = "fleetpulse.dispatch.events";
    public static final String DISPATCH_DLQ_TOPIC = "fleetpulse.dispatch.events.dlq";

    @Bean
    public NewTopic telemetryEventsTopic(
            @Value("${fleetpulse.kafka.topics.telemetry:" + TELEMETRY_TOPIC + "}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic telemetryDlqTopic(
            @Value("${fleetpulse.kafka.topics.telemetry-dlq:" + TELEMETRY_DLQ_TOPIC + "}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }

    @Bean
    public NewTopic dispatchEventsTopic(
            @Value("${fleetpulse.kafka.topics.dispatch:" + DISPATCH_TOPIC + "}") String topic) {
        return TopicBuilder.name(topic).partitions(3).replicas(1).build();
    }

    @Bean
    public NewTopic dispatchDlqTopic(
            @Value("${fleetpulse.kafka.topics.dispatch-dlq:" + DISPATCH_DLQ_TOPIC + "}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(KafkaOperations<Object, Object> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(
                template,
                (record, ex) -> {
                    log.error("Routing failed Kafka record from topic={} key={} to DLQ: {}",
                            record.topic(), record.key(), ex.getMessage());
                    return new TopicPartition(record.topic() + ".dlq", 0);
                });
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2L));
    }
}
