package com.devanshelectricals.order.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.order.dto.request.CancelOrderRequest;
import com.devanshelectricals.order.dto.response.OrderResponse;
import com.devanshelectricals.order.dto.response.OrderSummaryResponse;
import com.devanshelectricals.order.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders/admin")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Admin — Orders", description = "Order management for administrators")
@SecurityRequirement(name = "Bearer")
public class AdminOrderController {

    private final OrderService orderService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List all orders, optionally filtered by status")
    public ApiResponse<PagedResponse<OrderSummaryResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Orders fetched", orderService.listAllOrders(status, page, size));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get any order")
    public ApiResponse<OrderResponse> get(@PathVariable Long id) {
        return ApiResponse.success("Order fetched", orderService.getAnyOrder(id));
    }

    @PostMapping(value = "/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Cancel an order on the customer's behalf")
    public ApiResponse<OrderResponse> cancel(@PathVariable Long id, @RequestBody(required = false) CancelOrderRequest request) {
        log.info("Admin cancel: orderId={}", id);
        return ApiResponse.success("Cancellation requested",
                orderService.adminCancelOrder(id, request != null ? request : new CancelOrderRequest()));
    }
}
