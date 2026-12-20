package com.devanshelectricals.common.enums;

/**
 * Payment Service's state machine.
 * Happy path: INITIATED → PENDING → SUCCESS.
 * Failure: INITIATED/PENDING → FAILED (terminal).
 * UNKNOWN: a provider call timed out or its response was inconclusive — this
 * is NOT treated as FAILED (money may have actually moved); it is resolved
 * by reconciliation (a status check against the provider) into SUCCESS or
 * FAILED, never assumed.
 * Refund: SUCCESS → REFUND_PENDING → REFUNDED.
 */
public enum PaymentStatus {
    INITIATED,
    PENDING,
    SUCCESS,
    FAILED,
    UNKNOWN,
    REFUND_PENDING,
    REFUNDED
}
