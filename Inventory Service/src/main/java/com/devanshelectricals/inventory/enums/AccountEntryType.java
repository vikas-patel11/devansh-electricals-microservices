package com.devanshelectricals.inventory.enums;

/**
 * One line in a customer's or supplier's account statement. The entry's
 * amount is signed: positive increases what the party owes (customer) / is
 * owed (supplier), negative decreases it.
 */
public enum AccountEntryType {
    /** Balance carried over from before the account was opened here. */
    OPENING_BALANCE,
    /** Customer: a counter bill (+ bill total). */
    SALE,
    /** Customer: items returned from a bill (− return value). */
    SALE_RETURN,
    /** Customer: a bill was cancelled (− its remaining value). */
    SALE_CANCELLED,
    /** Customer: money received (−). */
    PAYMENT_RECEIVED,
    /** Customer: money paid back to the customer, e.g. a cash refund (+). */
    REFUND_PAID,
    /** Supplier: goods bought (+ purchase total incl. GST). */
    PURCHASE,
    /** Supplier: money paid to the supplier (−). */
    PAYMENT_MADE,
    /** Manual correction, either sign. */
    ADJUSTMENT
}
