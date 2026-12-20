package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundCompletedEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        BigDecimal amount,
        boolean success,
        String correlationId,
        Instant occurredAt
) {
    public static RefundCompletedEvent of(Long orderId, Long paymentId, BigDecimal amount, boolean success, String correlationId) {
        return new RefundCompletedEvent(UUID.randomUUID(), orderId, paymentId, amount, success, correlationId, Instant.now());
    }
}
