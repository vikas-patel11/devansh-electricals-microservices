package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record ShipmentDeliveredEvent(
        UUID eventId,
        Long orderId,
        Long shipmentId,
        String correlationId,
        Instant occurredAt
) {
    public static ShipmentDeliveredEvent of(Long orderId, Long shipmentId, String correlationId) {
        return new ShipmentDeliveredEvent(UUID.randomUUID(), orderId, shipmentId, correlationId, Instant.now());
    }
}
