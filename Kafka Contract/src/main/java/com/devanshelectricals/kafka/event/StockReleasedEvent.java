package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

/** Inventory Service → Order Service: confirms a release request was applied. */
public record StockReleasedEvent(
        UUID eventId,
        Long orderId,
        String correlationId,
        Instant occurredAt
) {
    public static StockReleasedEvent of(Long orderId, String correlationId) {
        return new StockReleasedEvent(UUID.randomUUID(), orderId, correlationId, Instant.now());
    }
}
