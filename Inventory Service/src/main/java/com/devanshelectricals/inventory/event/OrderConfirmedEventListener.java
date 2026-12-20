package com.devanshelectricals.inventory.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.inventory.service.InventoryService;
import com.devanshelectricals.kafka.event.OrderConfirmedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** When Order Service confirms an order, the reservation becomes permanent — deduct it instead of holding it. */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderConfirmedEventListener {

    private final InventoryService inventoryService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_ORDER_CONFIRMED, groupId = "inventory-service")
    public void onOrderConfirmed(String payload) {
        OrderConfirmedEvent event;
        try {
            event = objectMapper.readValue(payload, OrderConfirmedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize OrderConfirmedEvent, dropping message: {}", payload, ex);
            return;
        }

        if (!idempotencyGuard.tryMark(event.eventId().toString(), "ORDER_CONFIRMED")) {
            return;
        }

        inventoryService.confirmReservation(event.orderId());
    }
}
