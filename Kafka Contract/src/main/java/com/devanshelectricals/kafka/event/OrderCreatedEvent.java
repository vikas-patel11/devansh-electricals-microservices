package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Published by Order Service right after a PENDING order is persisted. */
public record OrderCreatedEvent(
        UUID eventId,
        Long orderId,
        String orderNumber,
        Long userId,
        List<OrderLineItem> items,
        BigDecimal totalAmount,
        String correlationId,
        Instant occurredAt
) {
    public static OrderCreatedEvent of(Long orderId, String orderNumber, Long userId,
                                        List<OrderLineItem> items, BigDecimal totalAmount, String correlationId) {
        return new OrderCreatedEvent(UUID.randomUUID(), orderId, orderNumber, userId, items, totalAmount, correlationId, Instant.now());
    }
}
