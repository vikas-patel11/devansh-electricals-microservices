package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.UUID;

public record ShipmentCreatedEvent(
        UUID eventId,
        Long orderId,
        Long shipmentId,
        String shipmentNumber,
        String correlationId,
        Instant occurredAt
) {
    public static ShipmentCreatedEvent of(Long orderId, Long shipmentId, String shipmentNumber, String correlationId) {
        return new ShipmentCreatedEvent(UUID.randomUUID(), orderId, shipmentId, shipmentNumber, correlationId, Instant.now());
    }
}
