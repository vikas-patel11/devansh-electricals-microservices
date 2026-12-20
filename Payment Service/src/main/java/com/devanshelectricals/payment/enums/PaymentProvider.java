package com.devanshelectricals.payment.enums;

public enum PaymentProvider {
    /** Local-development/testing adapter — no external call, deterministic outcome. Never used when Razorpay credentials are configured. */
    MOCK,
    RAZORPAY
}
