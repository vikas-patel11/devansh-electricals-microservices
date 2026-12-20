package com.devanshelectricals.payment.event;

import com.devanshelectricals.payment.entity.ProcessedEvent;
import com.devanshelectricals.payment.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Inbox dedup for Kafka events — same pattern as Inventory/Order Service. */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyGuard {

    private final ProcessedEventRepository processedEvents;

    @Transactional
    public boolean tryMark(String eventId, String eventType) {
        if (processedEvents.existsByEventId(eventId)) {
            log.debug("Skipping already-processed event: eventId={}, type={}", eventId, eventType);
            return false;
        }
        try {
            processedEvents.save(new ProcessedEvent(eventId, eventType));
            return true;
        } catch (DataIntegrityViolationException ex) {
            return false;
        }
    }
}
