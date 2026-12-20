package com.devanshelectricals.cart.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
public class CartResponse {
    private Long customerId;
    private List<CartItemResponse> items;
    private int itemCount;
    private BigDecimal subtotal;
    /** Variant ids that were silently dropped from the cart because Product Service confirmed they no longer exist or are inactive. */
    private List<Long> removedUnavailableItems;
}
