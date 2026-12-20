package com.devanshelectricals.product.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class ProductSummaryResponse {

    private Long id;
    private String name;
    private String description;
    private Long categoryId;
    private String categoryName;
    private List<String> imageUrls;
    private boolean active;
    /** Lowest selling price across active variants (discount price where set). */
    private BigDecimal lowestPrice;
    /** MRP of the variant that has the lowest selling price; equals lowestPrice when it has no discount. */
    private BigDecimal lowestPriceMrp;
    /** Biggest discount among active variants, in whole percent (0 when none). */
    private int maxDiscountPercent;
    private int variantCount;
    /** Brands this product is sold under (from its active variants). */
    private List<BrandChip> brands;
    /** Distinct sizes / colours across active variants, in the order they were added. */
    private List<String> sizes;
    private List<String> colors;

    /** Compact brand reference for cards and filters. */
    public record BrandChip(Long id, String name, String logoUrl) {
    }
}
