package com.devanshelectricals.order.event;

import com.devanshelectricals.order.entity.OutboxEvent;
import com.devanshelectricals.order.entity.OutboxStatus;
import com.devanshelectricals.order.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Separated from {@link OutboxPublisher} specifically so {@code @Transactional}
 * actually applies: calling a @Transactional method on `this` from within the
 * same class bypasses Spring's proxy entirely (the classic self-invocation
 * pitfall), so the per-event send-and-update-status step has to live on a
 * different bean that the poller calls into.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxEventSender {

    private static final int MAX_ATTEMPTS = 10;

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, String> stringKafkaTemplate;

    @Transactional
    public void send(OutboxEvent event) {
        try {
            stringKafkaTemplate.send(event.getTopic(), event.getMessageKey(), event.getPayload()).get();
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(LocalDateTime.now());
            outboxEventRepository.save(event);
            log.debug("Outbox published: eventType={}, orderId={}", event.getEventType(), event.getAggregateId());
        } catch (Exception ex) {
            event.setAttempts(event.getAttempts() + 1);
            event.setLastError(ex.getMessage());
            if (event.getAttempts() >= MAX_ATTEMPTS) {
                event.setStatus(OutboxStatus.FAILED);
                log.error("Outbox event permanently failed after {} attempts: eventType={}, orderId={}",
                        event.getAttempts(), event.getEventType(), event.getAggregateId(), ex);
            } else {
                log.warn("Outbox publish attempt {} failed for eventType={}, orderId={}: {}",
                        event.getAttempts(), event.getEventType(), event.getAggregateId(), ex.getMessage());
            }
            outboxEventRepository.save(event);
        }
    }
}
