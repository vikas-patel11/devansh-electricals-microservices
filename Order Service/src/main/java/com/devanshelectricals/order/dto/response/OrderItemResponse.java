package com.devanshelectricals.order.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class OrderItemResponse {
    private Long variantId;
    private String sku;
    private String productName;
    private String brandName;
    private int quantity;
    private BigDecimal unitPrice;
    private BigDecimal gstPercentage;
    private BigDecimal lineSubtotal;
    private BigDecimal lineGstAmount;
    private BigDecimal lineTotal;
}
