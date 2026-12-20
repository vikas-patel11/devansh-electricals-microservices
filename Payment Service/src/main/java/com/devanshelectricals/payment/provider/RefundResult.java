package com.devanshelectricals.payment.provider;

public record RefundResult(PaymentOutcome outcome, String providerRefundId, String failureReason) {
}
