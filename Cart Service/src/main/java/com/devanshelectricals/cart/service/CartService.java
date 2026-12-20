package com.devanshelectricals.cart.service;

import com.devanshelectricals.cart.dto.response.CartResponse;

public interface CartService {

    CartResponse getCart(Long customerId);

    CartResponse addItem(Long customerId, Long variantId, int quantity);

    CartResponse updateQuantity(Long customerId, Long variantId, int quantity);

    CartResponse removeItem(Long customerId, Long variantId);

    void clearCart(Long customerId);
}
