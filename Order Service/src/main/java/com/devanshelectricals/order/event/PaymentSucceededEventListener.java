package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.PaymentSucceededEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentSucceededEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_PAYMENT_SUCCEEDED, groupId = "order-service")
    public void onPaymentSucceeded(String payload) {
        PaymentSucceededEvent event;
        try {
            event = objectMapper.readValue(payload, PaymentSucceededEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize PaymentSucceededEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "PAYMENT_SUCCEEDED")) {
            return;
        }
        sagaService.handlePaymentSucceeded(event.orderId(), event.correlationId());
    }
}
