package com.devanshelectricals.payment.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.kafka.event.PaymentRequestedEvent;
import com.devanshelectricals.payment.service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentRequestedEventListener {

    private final PaymentService paymentService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_PAYMENT_REQUESTED, groupId = "payment-service")
    public void onPaymentRequested(String payload) {
        PaymentRequestedEvent event;
        try {
            event = objectMapper.readValue(payload, PaymentRequestedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize PaymentRequestedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "PAYMENT_REQUESTED")) {
            return;
        }
        paymentService.startPayment(event.orderId(), event.orderNumber(), event.userId(), event.amount(),
                event.paymentMethod() == null ? null : PaymentMethod.valueOf(event.paymentMethod()),
                event.correlationId());
    }
}
