package com.devanshelectricals.payment.provider;

public record WebhookOutcome(
        String providerEventId,
        String providerPaymentId,
        String providerOrderId,
        PaymentOutcome outcome,
        String failureReason
) {
}
