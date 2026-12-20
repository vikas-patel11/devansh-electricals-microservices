package com.devanshelectricals.payment.provider;

public enum PaymentOutcome {
    SUCCESS,
    FAILED,
    /** Still processing — known, just not finished (e.g. Razorpay order created, awaiting the customer). */
    PENDING,
    /** The call to the provider itself timed out or returned something inconclusive — money may or may not have moved. Never treated as FAILED. */
    UNKNOWN
}
