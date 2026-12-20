package com.devanshelectricals.inventory.enums;

/** How the value of returned items goes back to the customer. */
public enum RefundMode {
    CASH,
    UPI,
    CARD,
    BANK_TRANSFER,
    /** Reduce what the customer owes on their account (udhaar) instead of paying out. */
    ACCOUNT
}
