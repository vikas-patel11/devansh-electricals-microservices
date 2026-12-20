package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Inventory Service → Order Service: at least one line could not be reserved; nothing was reserved (all-or-nothing). */
public record StockReservationFailedEvent(
        UUID eventId,
        Long orderId,
        String reason,
        List<Long> unavailableVariantIds,
        String correlationId,
        Instant occurredAt
) {
    public static StockReservationFailedEvent of(Long orderId, String reason, List<Long> unavailableVariantIds, String correlationId) {
        return new StockReservationFailedEvent(UUID.randomUUID(), orderId, reason, unavailableVariantIds, correlationId, Instant.now());
    }
}
