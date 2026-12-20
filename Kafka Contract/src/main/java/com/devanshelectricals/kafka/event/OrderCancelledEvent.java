package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record OrderCancelledEvent(
        UUID eventId,
        Long orderId,
        String orderNumber,
        Long userId,
        String reason,
        String correlationId,
        Instant occurredAt
) {
    public static OrderCancelledEvent of(Long orderId, String orderNumber, Long userId, String reason, String correlationId) {
        return new OrderCancelledEvent(UUID.randomUUID(), orderId, orderNumber, userId, reason, correlationId, Instant.now());
    }
}
