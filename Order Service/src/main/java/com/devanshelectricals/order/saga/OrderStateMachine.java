package com.devanshelectricals.order.saga;

import com.devanshelectricals.common.enums.OrderStatus;
import com.devanshelectricals.common.exception.ConflictException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static com.devanshelectricals.common.enums.OrderStatus.*;

/**
 * The only place that decides whether an order is allowed to move from one
 * status to another. Every saga listener and the cancel endpoint go through
 * {@link #transition} rather than calling {@code order.setStatus(...)}
 * directly, so an out-of-order or duplicate event can never walk the order
 * backwards or past a terminal state.
 */
@Component
public class OrderStateMachine {

    private static final Map<OrderStatus, Set<OrderStatus>> ALLOWED = new EnumMap<>(OrderStatus.class);

    static {
        ALLOWED.put(PENDING, EnumSet.of(STOCK_RESERVATION_PENDING, CANCELLATION_PENDING));
        ALLOWED.put(STOCK_RESERVATION_PENDING, EnumSet.of(STOCK_RESERVED, STOCK_REJECTED, CANCELLATION_PENDING));
        ALLOWED.put(STOCK_RESERVED, EnumSet.of(PAYMENT_PENDING, CANCELLATION_PENDING));
        // CONFIRMED is reachable directly from PAYMENT_PENDING: this phase's
        // PaymentSucceededEvent listener doesn't currently go through an
        // explicit PAYMENT_PROCESSING step (no PaymentInitiatedEvent listener
        // yet — Payment Service, which would emit it, doesn't exist until
        // Phase 6). PAYMENT_PROCESSING stays in the enum and in this table for
        // when that's added, without narrowing what's valid today.
        ALLOWED.put(PAYMENT_PENDING, EnumSet.of(PAYMENT_PROCESSING, CONFIRMED, PAYMENT_FAILED, CANCELLATION_PENDING));
        ALLOWED.put(PAYMENT_PROCESSING, EnumSet.of(CONFIRMED, PAYMENT_FAILED, CANCELLATION_PENDING));
        ALLOWED.put(CONFIRMED, EnumSet.of(COMPLETED, CANCELLATION_PENDING));
        ALLOWED.put(CANCELLATION_PENDING, EnumSet.of(CANCELLED));
        // Terminal states: STOCK_REJECTED, PAYMENT_FAILED, CANCELLED, COMPLETED — no outgoing transitions.
        ALLOWED.put(STOCK_REJECTED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(PAYMENT_FAILED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(OrderStatus.class));
        ALLOWED.put(COMPLETED, EnumSet.noneOf(OrderStatus.class));
    }

    /** @return true if the transition was applied, false if {@code from == to} was already the case (idempotent no-op on redelivery). */
    public boolean canTransition(OrderStatus from, OrderStatus to) {
        if (from == to) {
            return false; // already there — treat as a no-op, not an error, so redelivered events are harmless
        }
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    /** Throws if the transition is not valid; returns normally (including the idempotent same-state case) otherwise. */
    public void requireValidOrNoop(OrderStatus from, OrderStatus to) {
        if (from == to) {
            return;
        }
        if (!canTransition(from, to)) {
            throw new ConflictException("Cannot move order from " + from + " to " + to);
        }
    }
}
