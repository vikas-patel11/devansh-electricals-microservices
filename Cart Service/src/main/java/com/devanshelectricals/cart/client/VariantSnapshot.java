package com.devanshelectricals.cart.client;

import java.math.BigDecimal;

/**
 * Mirrors the fields Cart Service needs from Product Service's
 * {@code ProductVariantResponse} JSON. Deliberately a separate, minimal type
 * here rather than a shared module dependency — Cart Service only cares
 * about a handful of fields, and this keeps it decoupled from Product
 * Service's exact response shape evolving.
 */
public record VariantSnapshot(
        Long id,
        Long productId,
        String productName,
        Long brandId,
        String brandName,
        String sku,
        BigDecimal price,
        BigDecimal discountPrice,
        BigDecimal effectivePrice,
        BigDecimal gstPercentage,
        String status
) {
    public boolean isActive() {
        return "ACTIVE".equals(status);
    }

    /** What the customer actually pays per unit — the discounted price when one is active, otherwise the regular price. */
    public BigDecimal effectiveUnitPrice() {
        return effectivePrice != null ? effectivePrice : price;
    }
}
