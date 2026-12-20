package com.devanshelectricals.order.event;

import com.devanshelectricals.order.entity.OutboxEvent;
import com.devanshelectricals.order.repository.OutboxEventRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Called from inside the SAME {@code @Transactional} method that writes the
 * Order/OrderItem rows (or updates an Order's status) — never on its own.
 * That's what makes this an outbox rather than just "save a row, then also
 * remember to send a message": the row and the entity change either both
 * commit or both roll back together.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    public void enqueue(Long aggregateId, String eventType, String topic, Object event, String correlationId) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            outboxEventRepository.save(OutboxEvent.builder()
                    .aggregateType("ORDER")
                    .aggregateId(aggregateId)
                    .eventType(eventType)
                    .topic(topic)
                    .messageKey(String.valueOf(aggregateId))
                    .payload(payload)
                    .build());
        } catch (Exception ex) {
            // A serialization failure here is a programming error (the event record
            // itself is malformed), not a transient infra issue — fail the whole
            // transaction rather than silently skip publishing.
            throw new IllegalStateException("Could not serialize outbox event " + eventType + " for order " + aggregateId, ex);
        }
    }
}
