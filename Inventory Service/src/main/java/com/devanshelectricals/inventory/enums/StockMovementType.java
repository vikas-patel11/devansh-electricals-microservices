package com.devanshelectricals.inventory.enums;

public enum StockMovementType {
    /** Admin added new stock (goods received). */
    STOCK_IN,
    /** Admin manual correction, increasing available quantity. */
    ADJUSTMENT_INCREASE,
    /** Admin manual correction, decreasing available quantity. */
    ADJUSTMENT_DECREASE,
    /** Order checkout moved quantity from available to reserved. */
    RESERVED,
    /** A reservation was released back to available (payment failed, cancellation, expiry). */
    RESERVATION_RELEASED,
    /** A reservation was confirmed — permanently deducted from reserved (order paid and confirmed). */
    RESERVATION_CONFIRMED,
    /**
     * A confirmed (already deducted) order was cancelled before dispatch, so its
     * units were put back into available stock.
     */
    CANCELLATION_RESTOCK,
    /** Goods bought from a supplier, recorded as a purchase (adds stock and updates cost). */
    PURCHASE,
    /** Sold at the shop counter (offline). */
    OFFLINE_SALE,
    /** An offline bill was cancelled/voided, so its units went back on the shelf. */
    OFFLINE_SALE_VOID,
    /** Items returned from an offline bill (partial return / credit note). */
    OFFLINE_RETURN,
    /** Sent out on a delivery challan. */
    CHALLAN_OUT,
    /** Received on an inward challan. */
    CHALLAN_IN,
    /** Came back on a returnable challan. */
    CHALLAN_RETURN,
    /** A challan was cancelled and its stock effect undone. */
    CHALLAN_CANCEL
}
