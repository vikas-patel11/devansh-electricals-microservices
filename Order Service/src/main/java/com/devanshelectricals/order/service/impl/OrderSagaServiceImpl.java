package com.devanshelectricals.order.service.impl;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.OrderStatus;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.kafka.event.NotificationRequestedEvent;
import com.devanshelectricals.kafka.event.OrderConfirmedEvent;
import com.devanshelectricals.kafka.event.PaymentRequestedEvent;
import com.devanshelectricals.kafka.event.RefundRequestedEvent;
import com.devanshelectricals.kafka.event.StockReleaseRequestedEvent;
import com.devanshelectricals.kafka.event.OrderCancelledEvent;
import com.devanshelectricals.kafka.event.ShippingAddress;
import com.devanshelectricals.order.entity.AddressSnapshot;
import com.devanshelectricals.order.entity.Order;
import com.devanshelectricals.order.event.OutboxService;
import com.devanshelectricals.order.repository.OrderRepository;
import com.devanshelectricals.order.saga.OrderStateMachine;
import com.devanshelectricals.order.service.OrderSagaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OrderSagaServiceImpl implements OrderSagaService {

    private final OrderRepository orders;
    private final OutboxService outbox;
    private final OrderStateMachine stateMachine;

    @Override
    public void handleStockReserved(Long orderId, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.PAYMENT_PENDING || order.getStatus() == OrderStatus.PAYMENT_PROCESSING
                || order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.COMPLETED) {
            log.debug("Ignoring StockReserved for orderId={}: already past that stage (status={})", orderId, order.getStatus());
            return; // idempotent on redelivery
        }
        if (order.getStatus() == OrderStatus.CANCELLATION_PENDING || order.getStatus() == OrderStatus.CANCELLED) {
            // Race: the cancel's release request can reach Inventory BEFORE the
            // reservation (different topics, no cross-topic ordering), making
            // that release a no-op. Release again now that the stock is held.
            outbox.enqueue(order.getId(), "STOCK_RELEASE_REQUESTED", AppConstants.TOPIC_STOCK_RELEASE_REQUESTED,
                    StockReleaseRequestedEvent.of(order.getId(), "Reserved after cancellation", correlationId),
                    correlationId);
            log.info("Stock reserved for already-cancelled order {} — release re-requested", orderId);
            return;
        }
        if (!stateMachine.canTransition(order.getStatus(), OrderStatus.STOCK_RESERVED)) {
            log.error("StockReserved for order {} in unexpected status {} — needs manual review", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.STOCK_RESERVED);

        // Immediately move on to requesting payment — STOCK_RESERVED is a
        // momentary state, not one we wait in.
        stateMachine.requireValidOrNoop(order.getStatus(), OrderStatus.PAYMENT_PENDING);
        order.setStatus(OrderStatus.PAYMENT_PENDING);

        outbox.enqueue(order.getId(), "PAYMENT_REQUESTED", AppConstants.TOPIC_PAYMENT_REQUESTED,
                PaymentRequestedEvent.of(order.getId(), order.getOrderNumber(), order.getUserId(), order.getTotalAmount(),
                        order.getPaymentMethod() == null ? null : order.getPaymentMethod().name(), correlationId),
                correlationId);

        log.info("Order {} moved to PAYMENT_PENDING, payment requested", orderId);
    }

    @Override
    public void handleStockReservationFailed(Long orderId, String reason, List<Long> unavailableVariantIds, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.STOCK_REJECTED) {
            return; // idempotent
        }
        if (!stateMachine.canTransition(order.getStatus(), OrderStatus.STOCK_REJECTED)) {
            // e.g. already cancelled by the customer — nothing was reserved, nothing to undo.
            log.info("Ignoring StockReservationFailed for order {} at status {}", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.STOCK_REJECTED);
        order.setFailureReason(reason);

        enqueueCustomerNotification(order, "ORDER_STOCK_REJECTED",
                Map.of("orderNumber", order.getOrderNumber(), "reason", reason), correlationId);

        log.info("Order {} rejected: insufficient stock for variants {}", orderId, unavailableVariantIds);
    }

    @Override
    public void handleStockReleased(Long orderId, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.CANCELLATION_PENDING) {
            stateMachine.requireValidOrNoop(order.getStatus(), OrderStatus.CANCELLED);
            order.setStatus(OrderStatus.CANCELLED);
            outbox.enqueue(order.getId(), "ORDER_CANCELLED", AppConstants.TOPIC_ORDER_CANCELLED,
                    OrderCancelledEvent.of(order.getId(), order.getOrderNumber(), order.getUserId(),
                            order.getCancelReason(), correlationId),
                    correlationId);
            enqueueCustomerNotification(order, "ORDER_CANCELLED",
                    Map.of("orderNumber", order.getOrderNumber()), correlationId);
            log.info("Order {} cancelled (stock release confirmed)", orderId);
        } else {
            // Release confirmation arriving for an order that's already in a
            // terminal state (e.g. PAYMENT_FAILED, which triggered the release
            // itself) — nothing further to do.
            log.debug("Stock release confirmed for orderId={} (status={}, no further transition needed)", orderId, order.getStatus());
        }
    }

    @Override
    public void handlePaymentInitiated(Long orderId, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() != OrderStatus.PAYMENT_PENDING) {
            // Already moved on (e.g. the succeeded event overtook this one) or
            // cancelled — never walk an order backwards.
            log.debug("Ignoring PaymentInitiated for orderId={} at status {}", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.PAYMENT_PROCESSING);
        log.info("Order {} moved to PAYMENT_PROCESSING", orderId);
    }

    @Override
    public void handlePaymentSucceeded(Long orderId, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.CONFIRMED || order.getStatus() == OrderStatus.COMPLETED) {
            return; // idempotent
        }
        if (order.getStatus() == OrderStatus.CANCELLATION_PENDING || order.getStatus() == OrderStatus.CANCELLED) {
            // Race: the customer cancelled while the payment was in flight, and
            // it went through anyway. The order stays cancelled; give the money back.
            outbox.enqueue(order.getId(), "REFUND_REQUESTED", AppConstants.TOPIC_REFUND_REQUESTED,
                    RefundRequestedEvent.of(order.getId(), null, order.getTotalAmount(),
                            "Payment succeeded after order was cancelled", correlationId),
                    correlationId);
            log.warn("Payment succeeded for already-cancelled order {} — refund requested", orderId);
            return;
        }
        if (!stateMachine.canTransition(order.getStatus(), OrderStatus.CONFIRMED)) {
            // Throwing here would make Kafka redeliver forever; log loudly instead.
            log.error("PaymentSucceeded for order {} in unexpected status {} — needs manual review", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.CONFIRMED);

        AddressSnapshot a = order.getShippingAddress();
        ShippingAddress shipTo = new ShippingAddress(a.getRecipientName(), a.getPhone(), a.getLine1(), a.getLine2(),
                a.getCity(), a.getState(), a.getPincode(), a.getCountry());
        int itemCount = order.getItems().stream().mapToInt(i -> i.getQuantity()).sum();

        outbox.enqueue(order.getId(), "ORDER_CONFIRMED", AppConstants.TOPIC_ORDER_CONFIRMED,
                OrderConfirmedEvent.of(order.getId(), order.getOrderNumber(), order.getUserId(), shipTo,
                        itemCount, order.getTotalAmount(), correlationId),
                correlationId);
        enqueueCustomerNotification(order, "ORDER_CONFIRMED",
                Map.of("orderNumber", order.getOrderNumber(), "totalAmount", order.getTotalAmount().toString()), correlationId);

        log.info("Order {} confirmed", orderId);
    }

    @Override
    public void handlePaymentFailed(Long orderId, String reason, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.PAYMENT_FAILED) {
            return; // idempotent
        }
        if (!stateMachine.canTransition(order.getStatus(), OrderStatus.PAYMENT_FAILED)) {
            // e.g. already cancelled by the customer — the cancel path already released stock.
            log.info("Ignoring PaymentFailed for order {} at status {}", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.PAYMENT_FAILED);
        order.setFailureReason(reason);

        outbox.enqueue(order.getId(), "STOCK_RELEASE_REQUESTED", AppConstants.TOPIC_STOCK_RELEASE_REQUESTED,
                StockReleaseRequestedEvent.of(order.getId(), "Payment failed: " + reason, correlationId),
                correlationId);
        enqueueCustomerNotification(order, "ORDER_PAYMENT_FAILED",
                Map.of("orderNumber", order.getOrderNumber(), "reason", reason), correlationId);

        log.info("Order {} payment failed: {}", orderId, reason);
    }

    @Override
    public void handleShipmentDispatched(Long orderId, String trackingNumber) {
        Order order = order(orderId);
        order.setDispatched(true);
        order.setTrackingNumber(trackingNumber);
        log.info("Order {} dispatched, tracking={}", orderId, trackingNumber);
    }

    @Override
    public void handleShipmentDelivered(Long orderId, String correlationId) {
        Order order = order(orderId);
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return; // idempotent
        }
        if (!stateMachine.canTransition(order.getStatus(), OrderStatus.COMPLETED)) {
            log.warn("ShipmentDelivered for order {} at status {} — not completing", orderId, order.getStatus());
            return;
        }
        order.setStatus(OrderStatus.COMPLETED);
        log.info("Order {} completed (delivered)", orderId);
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private Order order(Long orderId) {
        return orders.findById(orderId).orElseThrow(() -> new ResourceNotFoundException("Order", "id", orderId));
    }

    /**
     * {@code recipientEmail} is deliberately left null — Notification Service
     * resolves the customer's current email from {@code userId} via its own
     * User Service lookup rather than Order Service needing to carry (and risk
     * staling) a copy of it.
     */
    private void enqueueCustomerNotification(Order order, String templateKey, Map<String, String> params, String correlationId) {
        outbox.enqueue(order.getId(), "NOTIFICATION_REQUESTED", AppConstants.TOPIC_NOTIFICATION_REQUESTED,
                NotificationRequestedEvent.of(order.getUserId(), null, "EMAIL", templateKey, params, correlationId),
                correlationId);
    }
}
