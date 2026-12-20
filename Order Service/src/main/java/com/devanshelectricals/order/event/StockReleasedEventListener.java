package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.StockReleasedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockReleasedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_STOCK_RELEASED, groupId = "order-service")
    public void onStockReleased(String payload) {
        StockReleasedEvent event;
        try {
            event = objectMapper.readValue(payload, StockReleasedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize StockReleasedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "STOCK_RELEASED")) {
            return;
        }
        sagaService.handleStockReleased(event.orderId(), event.correlationId());
    }
}
