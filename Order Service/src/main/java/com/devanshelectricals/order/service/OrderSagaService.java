package com.devanshelectricals.order.service;

import java.util.List;

/**
 * Not exposed via REST — called only by this service's own Kafka listeners
 * as the saga progresses. Kept separate from {@link OrderService} (the
 * customer-facing API) to keep that interface's surface about what a
 * customer can ask for, not about internal event handling.
 */
public interface OrderSagaService {

    void handleStockReserved(Long orderId, String correlationId);

    void handleStockReservationFailed(Long orderId, String reason, List<Long> unavailableVariantIds, String correlationId);

    void handleStockReleased(Long orderId, String correlationId);

    /** Payment Service started collecting payment (e.g. Razorpay order created, customer at checkout). */
    void handlePaymentInitiated(Long orderId, String correlationId);

    void handlePaymentSucceeded(Long orderId, String correlationId);

    void handlePaymentFailed(Long orderId, String reason, String correlationId);

    /** Shipping Service handed the parcel to the courier — blocks customer self-cancellation from here on. */
    void handleShipmentDispatched(Long orderId, String trackingNumber);

    /** Shipping Service reports the parcel delivered → CONFIRMED becomes COMPLETED. */
    void handleShipmentDelivered(Long orderId, String correlationId);
}
