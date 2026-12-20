package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentInitiatedEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        BigDecimal amount,
        String correlationId,
        Instant occurredAt
) {
    public static PaymentInitiatedEvent of(Long orderId, Long paymentId, BigDecimal amount, String correlationId) {
        return new PaymentInitiatedEvent(UUID.randomUUID(), orderId, paymentId, amount, correlationId, Instant.now());
    }
}
