package com.devanshelectricals.order.client;

import java.math.BigDecimal;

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

    public BigDecimal effectiveUnitPrice() {
        return effectivePrice != null ? effectivePrice : price;
    }
}
