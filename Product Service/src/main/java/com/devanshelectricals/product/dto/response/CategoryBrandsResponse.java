package com.devanshelectricals.product.dto.response;

import java.util.List;

/**
 * For one category: how many products it has and which brands those products
 * come in (most products first). Used for category tiles and to show only the
 * relevant brands in the shop's brand filter.
 */
public record CategoryBrandsResponse(
        Long categoryId,
        long productCount,
        List<BrandCount> brands
) {
    public record BrandCount(Long id, String name, String logoUrl, long productCount) {
    }
}
