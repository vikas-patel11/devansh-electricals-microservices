package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.ShipmentDeliveredEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShipmentDeliveredEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_SHIPMENT_DELIVERED, groupId = "order-service")
    public void onShipmentDelivered(String payload) {
        ShipmentDeliveredEvent event;
        try {
            event = objectMapper.readValue(payload, ShipmentDeliveredEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize ShipmentDeliveredEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "SHIPMENT_DELIVERED")) {
            return;
        }
        sagaService.handleShipmentDelivered(event.orderId(), event.correlationId());
    }
}
