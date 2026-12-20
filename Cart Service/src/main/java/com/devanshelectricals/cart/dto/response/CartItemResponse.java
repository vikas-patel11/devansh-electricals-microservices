package com.devanshelectricals.cart.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Builder
public class CartItemResponse {
    private Long variantId;
    private String sku;
    private String productName;
    private String brandName;
    private BigDecimal unitPrice;
    private int quantity;
    private BigDecimal lineTotal;
    /** False when Product Service couldn't be reached and this line is showing a cached price. */
    private boolean priceVerified;
}
