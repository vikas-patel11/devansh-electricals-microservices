package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.StockReservationFailedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockReservationFailedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_STOCK_RESERVATION_FAILED, groupId = "order-service")
    public void onReservationFailed(String payload) {
        StockReservationFailedEvent event;
        try {
            event = objectMapper.readValue(payload, StockReservationFailedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize StockReservationFailedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "STOCK_RESERVATION_FAILED")) {
            return;
        }
        sagaService.handleStockReservationFailed(event.orderId(), event.reason(), event.unavailableVariantIds(), event.correlationId());
    }
}
