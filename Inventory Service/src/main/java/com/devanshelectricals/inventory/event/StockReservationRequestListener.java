package com.devanshelectricals.inventory.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.inventory.exception.StockReservationException;
import com.devanshelectricals.inventory.service.InventoryService;
import com.devanshelectricals.kafka.event.StockReservationRequestedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockReservationRequestListener {

    private final InventoryService inventoryService;
    private final InventoryEventPublisher publisher;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_STOCK_RESERVATION_REQUESTED, groupId = "inventory-service")
    public void onReservationRequested(String payload) {
        StockReservationRequestedEvent event;
        try {
            event = objectMapper.readValue(payload, StockReservationRequestedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize StockReservationRequestedEvent, dropping message: {}", payload, ex);
            return;
        }

        if (!idempotencyGuard.tryMark(event.eventId().toString(), "STOCK_RESERVATION_REQUESTED")) {
            return;
        }

        try {
            inventoryService.reserveForOrder(event.orderId(), event.items());
            publisher.publishReserved(event.orderId(), event.correlationId());
            log.info("Reservation succeeded for orderId={}", event.orderId());
        } catch (StockReservationException ex) {
            publisher.publishReservationFailed(event.orderId(), ex.getMessage(), ex.getUnavailableVariantIds(), event.correlationId());
            log.info("Reservation failed for orderId={}: {}", event.orderId(), ex.getMessage());
        }
    }
}
