package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Order Service → Inventory (deduct the reservation), Shipping (create a
 * shipment), Notification. Carries the shipping address snapshot and the
 * order's item count/total so Shipping Service never needs a synchronous
 * call back to Order Service.
 */
public record OrderConfirmedEvent(
        UUID eventId,
        Long orderId,
        String orderNumber,
        Long userId,
        ShippingAddress shippingAddress,
        int itemCount,
        BigDecimal totalAmount,
        String correlationId,
        Instant occurredAt
) {
    public static OrderConfirmedEvent of(Long orderId, String orderNumber, Long userId, ShippingAddress shippingAddress,
                                          int itemCount, BigDecimal totalAmount, String correlationId) {
        return new OrderConfirmedEvent(UUID.randomUUID(), orderId, orderNumber, userId, shippingAddress,
                itemCount, totalAmount, correlationId, Instant.now());
    }
}
