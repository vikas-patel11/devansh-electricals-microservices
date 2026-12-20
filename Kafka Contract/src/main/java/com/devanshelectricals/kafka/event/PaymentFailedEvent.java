package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record PaymentFailedEvent(
        UUID eventId,
        Long orderId,
        Long paymentId,
        String reason,
        String correlationId,
        Instant occurredAt
) {
    public static PaymentFailedEvent of(Long orderId, Long paymentId, String reason, String correlationId) {
        return new PaymentFailedEvent(UUID.randomUUID(), orderId, paymentId, reason, correlationId, Instant.now());
    }
}
