package com.devanshelectricals.inventory.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.inventory.service.InventoryService;
import com.devanshelectricals.kafka.event.StockReleaseRequestedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockReleaseRequestListener {

    private final InventoryService inventoryService;
    private final InventoryEventPublisher publisher;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_STOCK_RELEASE_REQUESTED, groupId = "inventory-service")
    public void onReleaseRequested(String payload) {
        StockReleaseRequestedEvent event;
        try {
            event = objectMapper.readValue(payload, StockReleaseRequestedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize StockReleaseRequestedEvent, dropping message: {}", payload, ex);
            return;
        }

        if (!idempotencyGuard.tryMark(event.eventId().toString(), "STOCK_RELEASE_REQUESTED")) {
            return;
        }

        inventoryService.releaseReservation(event.orderId(), event.reason());
        publisher.publishReleased(event.orderId(), event.correlationId());
        log.info("Stock released for orderId={}: reason={}", event.orderId(), event.reason());
    }
}
