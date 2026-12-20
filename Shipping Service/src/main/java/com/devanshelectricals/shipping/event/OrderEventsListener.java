package com.devanshelectricals.shipping.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.OrderCancelledEvent;
import com.devanshelectricals.kafka.event.OrderConfirmedEvent;
import com.devanshelectricals.shipping.service.ShipmentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderEventsListener {

    private final ShipmentService shipmentService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_ORDER_CONFIRMED, groupId = "shipping-service")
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
        shipmentService.createForConfirmedOrder(event);
    }

    @KafkaListener(topics = AppConstants.TOPIC_ORDER_CANCELLED, groupId = "shipping-service")
    public void onOrderCancelled(String payload) {
        OrderCancelledEvent event;
        try {
            event = objectMapper.readValue(payload, OrderCancelledEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize OrderCancelledEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "ORDER_CANCELLED")) {
            return;
        }
        shipmentService.cancelForOrder(event.orderId(), event.reason());
    }
}
