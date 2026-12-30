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
        Instant occurredAt,
        /* "UPI" or "COD"; null on events published before checkout offered a choice. */
        String paymentMethod
) {
    public static PaymentRequestedEvent of(Long orderId, String orderNumber, Long userId, BigDecimal amount,
                                           String paymentMethod, String correlationId) {
        return new PaymentRequestedEvent(UUID.randomUUID(), orderId, orderNumber, userId, amount, correlationId,
                Instant.now(), paymentMethod);
    }
}
