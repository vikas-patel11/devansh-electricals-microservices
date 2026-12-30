package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.payment.dto.PaymentResponse;

import java.math.BigDecimal;

public interface PaymentService {

    /** Kafka entry point: Order Service asked for payment on a stock-reserved order. */
    void startPayment(Long orderId, String orderNumber, Long userId, BigDecimal amount, PaymentMethod method, String correlationId);

    /** Admin: the money for a manual payment (UPI transfer or COD cash) has arrived. */
    PaymentResponse confirmReceived(Long paymentId);

    /** Admin: the money for a manual payment never arrived; fails the order. */
    PaymentResponse rejectUnreceived(Long paymentId);

    /** Admin: ship a cash-on-delivery order now and collect the cash later. */
    PaymentResponse acceptCashOnDelivery(Long paymentId);

    /** Admin: a pending manual refund has been sent to the customer. */
    PaymentResponse markRefunded(Long paymentId);

    /**
     * Provider webhook entry point. Returns normally (→ HTTP 200) for duplicates
     * and for events about payments already in a terminal state, so the
     * provider stops retrying; throws only for an invalid signature.
     */
    void handleWebhook(String rawPayload, String signatureHeader, String eventIdHeader);

    /** Resolves an UNKNOWN/PENDING payment by asking the provider directly. */
    PaymentResponse reconcile(Long paymentId);

    PaymentResponse refund(Long paymentId, BigDecimal amount, String reason, String correlationId);

    /** Kafka entry point for refunds requested by Order Service (cancellation after payment). */
    void refundForOrder(Long orderId, BigDecimal amount, String reason, String correlationId);

    PaymentResponse getForOrder(Long orderId, Long requestingUserId, boolean isAdmin);

    PaymentResponse getById(Long paymentId);
}
