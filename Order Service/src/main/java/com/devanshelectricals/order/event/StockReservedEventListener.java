package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.StockReservedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class StockReservedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_STOCK_RESERVED, groupId = "order-service")
    public void onStockReserved(String payload) {
        StockReservedEvent event;
        try {
            event = objectMapper.readValue(payload, StockReservedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize StockReservedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "STOCK_RESERVED")) {
            return;
        }
        sagaService.handleStockReserved(event.orderId(), event.correlationId());
    }
}
