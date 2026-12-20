package com.devanshelectricals.shipping.event;

import com.devanshelectricals.shipping.entity.ProcessedEvent;
import com.devanshelectricals.shipping.repository.ProcessedEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class IdempotencyGuard {

    private final ProcessedEventRepository processedEvents;

    @Transactional
    public boolean tryMark(String eventId, String eventType) {
        if (processedEvents.existsByEventId(eventId)) {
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
