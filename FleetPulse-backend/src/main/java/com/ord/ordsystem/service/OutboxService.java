package com.ord.ordsystem.service;

import com.ord.ordsystem.domain.OutboxEvent;
import com.ord.ordsystem.events.EventEnvelope;
import com.ord.ordsystem.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

/**
 * Persists domain events into {@code event_outbox} inside the caller's database transaction.
 */
@Service
public class OutboxService {

    private final OutboxEventRepository outboxRepo;
    private final ObjectMapper objectMapper;

    public OutboxService(OutboxEventRepository outboxRepo, ObjectMapper objectMapper) {
        this.outboxRepo = outboxRepo;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public <T> OutboxEvent enqueue(String aggregateType, UUID aggregateId, String eventType,
                                   String topic, String partitionKey, T payload) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope<T> envelope = EventEnvelope.v1(eventId, eventType, aggregateId, payload);
        String json = objectMapper.writeValueAsString(envelope);
        OutboxEvent event = new OutboxEvent(
                eventId, aggregateType, aggregateId, eventType, topic, partitionKey, json);
        return outboxRepo.save(event);
    }
}
