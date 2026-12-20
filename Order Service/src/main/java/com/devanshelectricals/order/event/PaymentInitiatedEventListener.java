package com.devanshelectricals.order.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.PaymentInitiatedEvent;
import com.devanshelectricals.order.service.OrderSagaService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentInitiatedEventListener {

    private final OrderSagaService sagaService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_PAYMENT_INITIATED, groupId = "order-service")
    public void onPaymentInitiated(String payload) {
        PaymentInitiatedEvent event;
        try {
            event = objectMapper.readValue(payload, PaymentInitiatedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize PaymentInitiatedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "PAYMENT_INITIATED")) {
            return;
        }
        sagaService.handlePaymentInitiated(event.orderId(), event.correlationId());
    }
}
