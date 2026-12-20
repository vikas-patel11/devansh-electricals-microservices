package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

/** Inventory Service → Order Service: every line of the order was reserved successfully. */
public record StockReservedEvent(
        UUID eventId,
        Long orderId,
        String correlationId,
        Instant occurredAt
) {
    public static StockReservedEvent of(Long orderId, String correlationId) {
        return new StockReservedEvent(UUID.randomUUID(), orderId, correlationId, Instant.now());
    }
}
