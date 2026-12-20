package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentSucceededEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        BigDecimal amount,
        String providerReference,
        String correlationId,
        Instant occurredAt
) {
    public static PaymentSucceededEvent of(Long orderId, Long paymentId, BigDecimal amount, String providerReference, String correlationId) {
        return new PaymentSucceededEvent(UUID.randomUUID(), orderId, paymentId, amount, providerReference, correlationId, Instant.now());
    }
}
