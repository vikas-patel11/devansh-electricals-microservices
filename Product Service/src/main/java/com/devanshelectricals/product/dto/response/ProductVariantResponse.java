package com.devanshelectricals.product.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class ProductVariantResponse {

    private Long id;
    private Long productId;
    private String productName;
    private Long brandId;
    private String brandName;
    private String sku;
    private BigDecimal price;
    private BigDecimal discountPrice;
    private BigDecimal effectivePrice;
    private BigDecimal gstPercentage;
    private String specifications;
    private String unit;
    private String size;
    private String color;
    private BigDecimal weight;
    private String status;
    private LocalDateTime createdAt;
}
