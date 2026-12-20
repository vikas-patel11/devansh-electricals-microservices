package com.devanshelectricals.common.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class ProductVariantDto {
    private Long variantId;
    private String productName;
    private String brandName;
    private String specifications;
    private BigDecimal price;
    private String sku;
}
