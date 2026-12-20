package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Order Service → Payment Service: stock is reserved, start collecting payment. */
public record PaymentRequestedEvent(
        UUID eventId,
        Long orderId,
        String orderNumber,
        Long userId,
        BigDecimal amount,
        String correlationId,
        Instant occurredAt
) {
    public static PaymentRequestedEvent of(Long orderId, String orderNumber, Long userId, BigDecimal amount, String correlationId) {
        return new PaymentRequestedEvent(UUID.randomUUID(), orderId, orderNumber, userId, amount, correlationId, Instant.now());
    }
}
