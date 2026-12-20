package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.PaymentFailedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentFailedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_PAYMENT_FAILED, groupId = "order-service")
    public void onPaymentFailed(String payload) {
        PaymentFailedEvent event;
        try {
            event = objectMapper.readValue(payload, PaymentFailedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize PaymentFailedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "PAYMENT_FAILED")) {
            return;
        }
        sagaService.handlePaymentFailed(event.orderId(), event.reason(), event.correlationId());
    }
}
