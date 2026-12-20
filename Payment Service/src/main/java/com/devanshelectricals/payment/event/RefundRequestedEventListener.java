package com.devanshelectricals.payment.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.RefundRequestedEvent;
import com.devanshelectricals.payment.service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Order Service requests a refund when a paid (CONFIRMED) order is cancelled. */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefundRequestedEventListener {

    private final PaymentService paymentService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_REFUND_REQUESTED, groupId = "payment-service")
    public void onRefundRequested(String payload) {
        RefundRequestedEvent event;
        try {
            event = objectMapper.readValue(payload, RefundRequestedEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize RefundRequestedEvent, dropping message: {}", payload, ex);
            return;
        }
        if (!idempotencyGuard.tryMark(event.eventId().toString(), "REFUND_REQUESTED")) {
            return;
        }
        paymentService.refundForOrder(event.orderId(), event.amount(), event.reason(), event.correlationId());
    }
}
