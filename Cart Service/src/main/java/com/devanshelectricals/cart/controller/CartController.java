package com.devanshelectricals.cart.controller;

import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.cart.dto.request.AddCartItemRequest;
import com.devanshelectricals.cart.dto.request.UpdateCartItemRequest;
import com.devanshelectricals.cart.dto.response.CartResponse;
import com.devanshelectricals.cart.service.CartService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Cart", description = "Customer shopping cart, backed entirely by Redis")
@SecurityRequirement(name = "Bearer")
public class CartController {

    private final CartService cartService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get my cart", description = "Every line is re-validated against Product Service; unavailable items are dropped and reported.")
    public ApiResponse<CartResponse> getCart(HttpServletRequest request) {
        return ApiResponse.success("Cart fetched", cartService.getCart(customerId(request)));
    }

    @PostMapping(value = "/items", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add an item to my cart")
    public ApiResponse<CartResponse> addItem(HttpServletRequest request, @Valid @RequestBody AddCartItemRequest body) {
        log.info("Adding to cart: variantId={}, quantity={}", body.getVariantId(), body.getQuantity());
        return ApiResponse.success("Item added", cartService.addItem(customerId(request), body.getVariantId(), body.getQuantity()));
    }

    @PutMapping(value = "/items/{variantId}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update an item's quantity")
    public ApiResponse<CartResponse> updateItem(HttpServletRequest request, @PathVariable Long variantId, @Valid @RequestBody UpdateCartItemRequest body) {
        log.info("Updating cart item: variantId={}, quantity={}", variantId, body.getQuantity());
        return ApiResponse.success("Item updated", cartService.updateQuantity(customerId(request), variantId, body.getQuantity()));
    }

    @DeleteMapping(value = "/items/{variantId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Remove an item from my cart")
    public ApiResponse<CartResponse> removeItem(HttpServletRequest request, @PathVariable Long variantId) {
        log.info("Removing cart item: variantId={}", variantId);
        return ApiResponse.success("Item removed", cartService.removeItem(customerId(request), variantId));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Clear my entire cart")
    public void clearCart(HttpServletRequest request) {
        log.info("Clearing cart");
        cartService.clearCart(customerId(request));
    }

    /**
     * The shared StatelessJwtAuthenticationFilter (Devansh Common) sets this
     * attribute from the token's own {@code userId} claim — Cart Service never
     * trusts a path/query parameter for whose cart this is, only the token.
     */
    private Long customerId(HttpServletRequest request) {
        Object userId = request.getAttribute("userId");
        if (userId == null) {
            throw new UnauthorizedException("A valid access token is required.");
        }
        return (Long) userId;
    }
}
