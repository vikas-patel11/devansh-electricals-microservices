package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Order Service → Inventory Service: reserve stock for every line of an order, all-or-nothing. */
public record StockReservationRequestedEvent(
        UUID eventId,
        Long orderId,
        List<OrderLineItem> items,
        String correlationId,
        Instant occurredAt
) {
    public static StockReservationRequestedEvent of(Long orderId, List<OrderLineItem> items, String correlationId) {
        return new StockReservationRequestedEvent(UUID.randomUUID(), orderId, items, correlationId, Instant.now());
    }
}
