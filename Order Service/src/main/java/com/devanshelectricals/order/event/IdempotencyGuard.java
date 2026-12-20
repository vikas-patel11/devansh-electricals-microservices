package com.devanshelectricals.order.event;

import com.devanshelectricals.order.entity.ProcessedEvent;
import com.devanshelectricals.order.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Inbox dedup for events this service consumes — same pattern as Inventory Service's IdempotencyGuard. */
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
            log.debug("Concurrent redelivery detected for eventId={}, skipping", eventId);
            return false;
        }
    }
}
