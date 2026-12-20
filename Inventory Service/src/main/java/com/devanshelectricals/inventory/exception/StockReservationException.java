package com.devanshelectricals.inventory.exception;

import java.util.List;

/**
 * Thrown when one or more lines of an order cannot be fully reserved.
 * Unchecked, so it rolls back the surrounding {@code @Transactional} method —
 * any {@code InventoryItemRepository.reserve} calls for OTHER lines of the
 * same order that already succeeded in this same transaction are undone too,
 * giving true all-or-nothing reservation without manual compensation.
 */
public class StockReservationException extends RuntimeException {

    private final Long orderId;
    private final List<Long> unavailableVariantIds;

    public StockReservationException(Long orderId, List<Long> unavailableVariantIds) {
        super("Insufficient stock for order " + orderId + ": variants " + unavailableVariantIds + " could not be reserved");
        this.orderId = orderId;
        this.unavailableVariantIds = unavailableVariantIds;
    }

    public Long getOrderId() {
        return orderId;
    }

    public List<Long> getUnavailableVariantIds() {
        return unavailableVariantIds;
    }
}
