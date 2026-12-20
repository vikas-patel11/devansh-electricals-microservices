package com.devanshelectricals.payment.provider;

public record PaymentInitiationResult(
        PaymentOutcome outcome,
        String providerPaymentId,
        String providerOrderId,
        String failureReason
) {
}
