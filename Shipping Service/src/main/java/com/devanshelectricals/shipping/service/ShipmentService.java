package com.devanshelectricals.shipping.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.kafka.event.OrderConfirmedEvent;
import com.devanshelectricals.shipping.dto.DispatchRequest;
import com.devanshelectricals.shipping.dto.ShipmentResponse;
import com.devanshelectricals.shipping.dto.StatusUpdateRequest;

public interface ShipmentService {

    /** Kafka: a paid order is ready to ship. Idempotent per orderId. */
    void createForConfirmedOrder(OrderConfirmedEvent event);

    /** Kafka: the order was cancelled — cancel the shipment if it hasn't left yet. */
    void cancelForOrder(Long orderId, String reason);

    ShipmentResponse getForOrder(Long orderId, Long requestingUserId, boolean isAdmin);

    PagedResponse<ShipmentResponse> list(String status, int page, int size);

    ShipmentResponse dispatch(Long shipmentId, DispatchRequest request);

    ShipmentResponse updateStatus(Long shipmentId, StatusUpdateRequest request);
}
