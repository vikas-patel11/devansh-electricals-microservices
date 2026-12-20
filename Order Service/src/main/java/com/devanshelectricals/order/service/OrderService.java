package com.devanshelectricals.order.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.order.dto.request.CancelOrderRequest;
import com.devanshelectricals.order.dto.request.CheckoutRequest;
import com.devanshelectricals.order.dto.response.OrderResponse;
import com.devanshelectricals.order.dto.response.OrderSummaryResponse;

public interface OrderService {

    /**
     * @param bearerToken the caller's own token, forwarded to Cart Service and
     *                     User Service so each enforces its own "this belongs
     *                     to you" check independently.
     * @param idempotencyKey nullable; when present and already seen for this
     *                        user, returns the previously created order instead
     *                        of creating a second one.
     */
    OrderResponse checkout(Long userId, String bearerToken, CheckoutRequest request, String idempotencyKey);

    OrderResponse getOrder(Long userId, Long orderId);

    PagedResponse<OrderSummaryResponse> listOrders(Long userId, int page, int size);

    OrderResponse cancelOrder(Long userId, Long orderId, CancelOrderRequest request);

    // ───────────────────────────────────────────────────────────────── admin

    PagedResponse<OrderSummaryResponse> listAllOrders(String status, int page, int size);

    OrderResponse getAnyOrder(Long orderId);

    /** Admin cancellation — same rules as the customer's, without the ownership check. */
    OrderResponse adminCancelOrder(Long orderId, CancelOrderRequest request);
}
