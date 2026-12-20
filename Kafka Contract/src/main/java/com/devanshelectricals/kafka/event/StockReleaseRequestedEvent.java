package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

/** Order Service → Inventory Service: compensating action — release a previously reserved order's stock (payment failed, cancellation, expiry). */
public record StockReleaseRequestedEvent(
        UUID eventId,
        Long orderId,
        String reason,
        String correlationId,
        Instant occurredAt
) {
    public static StockReleaseRequestedEvent of(Long orderId, String reason, String correlationId) {
        return new StockReleaseRequestedEvent(UUID.randomUUID(), orderId, reason, correlationId, Instant.now());
    }
}
