package com.devanshelectricals.inventory.event;

import com.devanshelectricals.inventory.entity.ProcessedEvent;
import com.devanshelectricals.inventory.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inbox dedup: every Kafka listener in this service calls
 * {@link #tryMark(String, String)} before acting. The existence check is a
 * fast path; the unique constraint on {@code processed_events.event_id} is
 * what actually makes this safe under concurrent redelivery — a losing
 * concurrent insert surfaces as {@link DataIntegrityViolationException},
 * which is treated the same as "already processed".
 */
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
