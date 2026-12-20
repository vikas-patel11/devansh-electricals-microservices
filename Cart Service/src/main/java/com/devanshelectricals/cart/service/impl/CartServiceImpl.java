package com.devanshelectricals.cart.service.impl;

import com.devanshelectricals.cart.client.ProductServiceClient;
import com.devanshelectricals.cart.client.VariantLookupResult;
import com.devanshelectricals.cart.client.VariantSnapshot;
import com.devanshelectricals.cart.dto.response.CartItemResponse;
import com.devanshelectricals.cart.dto.response.CartResponse;
import com.devanshelectricals.cart.model.Cart;
import com.devanshelectricals.cart.model.CartItem;
import com.devanshelectricals.cart.repository.CartRepository;
import com.devanshelectricals.cart.service.CartService;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.exception.ServiceUnavailableException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class CartServiceImpl implements CartService {

    private final CartRepository cartRepository;
    private final ProductServiceClient productServiceClient;

    @Override
    public CartResponse getCart(Long customerId) {
        Cart cart = cartRepository.find(customerId).orElseGet(() -> emptyCart(customerId));
        return buildResponseAndPersistChanges(cart);
    }

    @Override
    public CartResponse addItem(Long customerId, Long variantId, int quantity) {
        VariantLookupResult lookup = productServiceClient.getVariant(variantId);
        if (lookup.status() == VariantLookupResult.Status.NOT_FOUND) {
            throw new ResourceNotFoundException("Product variant", "id", variantId);
        }
        if (lookup.status() == VariantLookupResult.Status.UNAVAILABLE) {
            throw new ServiceUnavailableException("Could not verify the product right now. Please try again.");
        }
        VariantSnapshot variant = lookup.snapshot();
        if (!variant.isActive()) {
            throw new BadRequestException("This product is no longer available.");
        }

        Cart cart = cartRepository.find(customerId).orElseGet(() -> emptyCart(customerId));
        CartItem existing = cart.getItems().get(variantId);
        int newQuantity = (existing != null ? existing.getQuantity() : 0) + quantity;
        if (newQuantity > 999) {
            throw new BadRequestException("Quantity cannot exceed 999 for a single item.");
        }

        cart.getItems().put(variantId, CartItem.builder()
                .variantId(variantId)
                .quantity(newQuantity)
                .lastKnownSku(variant.sku())
                .lastKnownProductName(variant.productName())
                .lastKnownPrice(variant.effectiveUnitPrice())
                .addedAt(existing != null ? existing.getAddedAt() : Instant.now())
                .build());

        log.info("Cart item added: customerId={}, variantId={}, quantity={}", customerId, variantId, newQuantity);
        return buildResponseAndPersistChanges(cart);
    }

    @Override
    public CartResponse updateQuantity(Long customerId, Long variantId, int quantity) {
        Cart cart = cartRepository.find(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "customerId", customerId));
        CartItem item = cart.getItems().get(variantId);
        if (item == null) {
            throw new ResourceNotFoundException("Cart item", "variantId", variantId);
        }
        item.setQuantity(quantity);
        log.info("Cart item quantity updated: customerId={}, variantId={}, quantity={}", customerId, variantId, quantity);
        return buildResponseAndPersistChanges(cart);
    }

    @Override
    public CartResponse removeItem(Long customerId, Long variantId) {
        Cart cart = cartRepository.find(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Cart", "customerId", customerId));
        if (cart.getItems().remove(variantId) == null) {
            throw new ResourceNotFoundException("Cart item", "variantId", variantId);
        }
        log.info("Cart item removed: customerId={}, variantId={}", customerId, variantId);
        return buildResponseAndPersistChanges(cart);
    }

    @Override
    public void clearCart(Long customerId) {
        cartRepository.delete(customerId);
        log.info("Cart cleared: customerId={}", customerId);
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private Cart emptyCart(Long customerId) {
        return Cart.builder().customerId(customerId).items(new LinkedHashMap<>()).updatedAt(Instant.now()).build();
    }

    /**
     * Re-validates every line against Product Service, drops lines that are
     * confirmed gone (persisting the removal), and refreshes the cached
     * price/name for lines that are still active — so the next time Product
     * Service is unreachable, the fallback data shown is as fresh as possible.
     */
    private CartResponse buildResponseAndPersistChanges(Cart cart) {
        List<CartItemResponse> responses = new ArrayList<>();
        List<Long> removed = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int totalQuantity = 0;

        Map<Long, CartItem> remaining = new LinkedHashMap<>();
        for (Map.Entry<Long, CartItem> entry : cart.getItems().entrySet()) {
            Long variantId = entry.getKey();
            CartItem item = entry.getValue();
            VariantLookupResult lookup = productServiceClient.getVariant(variantId);

            if (lookup.status() == VariantLookupResult.Status.NOT_FOUND) {
                removed.add(variantId);
                continue;
            }

            boolean verified = lookup.status() == VariantLookupResult.Status.FOUND && lookup.snapshot().isActive();
            VariantSnapshot snapshot = lookup.snapshot();

            String sku = verified ? snapshot.sku() : item.getLastKnownSku();
            String productName = verified ? snapshot.productName() : item.getLastKnownProductName();
            BigDecimal price = verified ? snapshot.effectiveUnitPrice() : item.getLastKnownPrice();
            String brandName = verified ? snapshot.brandName() : null;

            if (verified) {
                item.setLastKnownSku(sku);
                item.setLastKnownProductName(productName);
                item.setLastKnownPrice(price);
            } else if (lookup.status() == VariantLookupResult.Status.FOUND && !snapshot.isActive()) {
                // Confirmed inactive (not just unreachable) — drop it, same as NOT_FOUND.
                removed.add(variantId);
                continue;
            }

            remaining.put(variantId, item);

            BigDecimal lineTotal = price != null ? price.multiply(BigDecimal.valueOf(item.getQuantity())) : BigDecimal.ZERO;
            subtotal = subtotal.add(lineTotal);
            totalQuantity += item.getQuantity();

            responses.add(CartItemResponse.builder()
                    .variantId(variantId)
                    .sku(sku)
                    .productName(productName)
                    .brandName(brandName)
                    .unitPrice(price)
                    .quantity(item.getQuantity())
                    .lineTotal(lineTotal)
                    .priceVerified(verified)
                    .build());
        }

        cart.setItems(remaining);
        cart.setUpdatedAt(Instant.now());
        cartRepository.save(cart);

        return CartResponse.builder()
                .customerId(cart.getCustomerId())
                .items(responses)
                .itemCount(totalQuantity)
                .subtotal(subtotal)
                .removedUnavailableItems(removed)
                .build();
    }
}
