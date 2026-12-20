package com.devanshelectricals.order.controller;

import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.order.dto.request.CancelOrderRequest;
import com.devanshelectricals.order.dto.request.CheckoutRequest;
import com.devanshelectricals.order.dto.response.OrderResponse;
import com.devanshelectricals.order.dto.response.OrderSummaryResponse;
import com.devanshelectricals.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Orders", description = "Checkout and order lifecycle")
@SecurityRequirement(name = "Bearer")
public class OrderController {

    private final OrderService orderService;

    @PostMapping(value = "/checkout", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Place an order from the current cart",
            description = "Retrieves the current cart and current product prices, reserves stock, and starts the payment saga. " +
                    "Send an Idempotency-Key header to make a retried request safe.")
    public ApiResponse<OrderResponse> checkout(
            HttpServletRequest httpRequest,
            @Valid @RequestBody CheckoutRequest request,
            @Parameter(description = "Optional — repeating the same key returns the order already created for it instead of creating a duplicate")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        log.info("Checkout requested: userId={}, shippingAddressId={}", userId(httpRequest), request.getShippingAddressId());
        OrderResponse response = orderService.checkout(userId(httpRequest), bearerToken(httpRequest), request, idempotencyKey);
        return ApiResponse.success("Order placed", response);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get one of my orders")
    public ApiResponse<OrderResponse> getOrder(HttpServletRequest httpRequest, @PathVariable Long id) {
        return ApiResponse.success("Order fetched", orderService.getOrder(userId(httpRequest), id));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List my orders")
    public ApiResponse<PagedResponse<OrderSummaryResponse>> listOrders(
            HttpServletRequest httpRequest,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Orders fetched", orderService.listOrders(userId(httpRequest), page, size));
    }

    @PostMapping(value = "/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Cancel an order", description = "Only possible before it reaches CONFIRMED; triggers a stock release.")
    public ApiResponse<OrderResponse> cancelOrder(HttpServletRequest httpRequest, @PathVariable Long id,
                                                    @RequestBody(required = false) CancelOrderRequest request) {
        log.info("Cancel requested: orderId={}", id);
        CancelOrderRequest body = request != null ? request : new CancelOrderRequest();
        return ApiResponse.success("Cancellation requested", orderService.cancelOrder(userId(httpRequest), id, body));
    }

    private Long userId(HttpServletRequest request) {
        Object userId = request.getAttribute("userId");
        if (userId == null) {
            throw new UnauthorizedException("A valid access token is required.");
        }
        return (Long) userId;
    }

    private String bearerToken(HttpServletRequest request) {
        return request.getHeader("Authorization");
    }
}
