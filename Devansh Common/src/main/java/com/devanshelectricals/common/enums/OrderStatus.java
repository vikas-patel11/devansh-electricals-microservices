package com.devanshelectricals.common.enums;

/**
 * Order Service's state machine. Transitions are enforced by Order Service
 * (see its OrderStateMachine) — this enum just names the valid states.
 *
 * Happy path: PENDING → STOCK_RESERVATION_PENDING → STOCK_RESERVED →
 * PAYMENT_PENDING → PAYMENT_PROCESSING → CONFIRMED → COMPLETED.
 *
 * Failure branches: STOCK_RESERVATION_PENDING → STOCK_REJECTED (terminal);
 * PAYMENT_PENDING/PAYMENT_PROCESSING → PAYMENT_FAILED (terminal, stock released);
 * any pre-CONFIRMED state → CANCELLATION_PENDING → CANCELLED (terminal, stock released
 * and/or refund triggered depending on how far the order had progressed).
 */
public enum OrderStatus {
    PENDING,
    STOCK_RESERVATION_PENDING,
    STOCK_RESERVED,
    STOCK_REJECTED,
    PAYMENT_PENDING,
    PAYMENT_PROCESSING,
    PAYMENT_FAILED,
    CONFIRMED,
    CANCELLATION_PENDING,
    CANCELLED,
    COMPLETED
}
