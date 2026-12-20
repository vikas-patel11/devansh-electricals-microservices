package com.devanshelectricals.inventory.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class InventoryResponse {
    private Long variantId;
    private Long productId;
    private String sku;
    private String productName;
    private String brandName;
    private String categoryName;
    private String variantLabel;
    /** Selling price per unit before GST. */
    private BigDecimal sellingPrice;
    private BigDecimal gstPercentage;
    private String hsnCode;
    /** Weighted-average purchase cost per unit (before GST); null until a purchase is recorded. */
    private BigDecimal averageCost;
    private BigDecimal lastPurchaseCost;
    private int availableQuantity;
    private int reservedQuantity;
    private int totalQuantity;
    private int lowStockThreshold;
    private boolean lowStock;
    private boolean active;
    private LocalDateTime updatedAt;
}
