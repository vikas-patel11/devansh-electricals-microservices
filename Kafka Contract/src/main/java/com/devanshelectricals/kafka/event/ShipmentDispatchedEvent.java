package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record ShipmentDispatchedEvent(
        UUID eventId,
        Long orderId,
        Long shipmentId,
        String trackingNumber,
        String correlationId,
        Instant occurredAt
) {
    public static ShipmentDispatchedEvent of(Long orderId, Long shipmentId, String trackingNumber, String correlationId) {
        return new ShipmentDispatchedEvent(UUID.randomUUID(), orderId, shipmentId, trackingNumber, correlationId, Instant.now());
    }
}
