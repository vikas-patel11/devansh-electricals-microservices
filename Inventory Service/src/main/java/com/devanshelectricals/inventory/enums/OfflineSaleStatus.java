package com.devanshelectricals.inventory.enums;

public enum OfflineSaleStatus {
    COMPLETED,
    /** Some items were returned; the rest stay sold. */
    PARTIALLY_RETURNED,
    /** Every item was returned through returns. */
    RETURNED,
    /** Cancelled after billing (mistake): remaining stock was put back and the sale reversed in reports. */
    VOIDED
}
