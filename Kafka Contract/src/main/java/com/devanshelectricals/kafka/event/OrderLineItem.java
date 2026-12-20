package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;

/**
 * Shared value object carried inside order/reservation events — not an entity, just a line snapshot.
 * {@code unitPrice} is the effective (after-discount) price per unit, excluding GST.
 * {@code gstPercentage} may be null on events published before it was added.
 */
public record OrderLineItem(
        Long variantId,
        String sku,
        String productName,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal gstPercentage
) {
    /** Backwards-compatible constructor for callers that don't carry GST. */
    public OrderLineItem(Long variantId, String sku, String productName, int quantity, BigDecimal unitPrice) {
        this(variantId, sku, productName, quantity, unitPrice, null);
    }
}
