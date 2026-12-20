package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.ShipmentDispatchedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ShipmentDispatchedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_SHIPMENT_DISPATCHED, groupId = "order-service")
    public void onShipmentDispatched(String payload) {
        ShipmentDispatchedEvent event;
        try {
            event = objectMapper.readValue(payload, ShipmentDispatchedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize ShipmentDispatchedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "SHIPMENT_DISPATCHED")) {
            return;
        }
        sagaService.handleShipmentDispatched(event.orderId(), event.trackingNumber());
    }
}
