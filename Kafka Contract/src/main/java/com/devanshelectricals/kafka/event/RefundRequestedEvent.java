package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record RefundRequestedEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        BigDecimal amount,
        String reason,
        String correlationId,
        Instant occurredAt
) {
    public static RefundRequestedEvent of(Long orderId, Long paymentId, BigDecimal amount, String reason, String correlationId) {
        return new RefundRequestedEvent(UUID.randomUUID(), orderId, paymentId, amount, reason, correlationId, Instant.now());
    }
}
