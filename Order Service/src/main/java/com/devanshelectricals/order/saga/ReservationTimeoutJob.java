package com.devanshelectricals.order.saga;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.OrderStatus;
import com.devanshelectricals.kafka.event.StockReleaseRequestedEvent;
import com.devanshelectricals.order.entity.Order;
import com.devanshelectricals.order.event.OutboxService;
import com.devanshelectricals.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Saga timeout for the stock step: an order still at STOCK_RESERVATION_PENDING
 * after {@code order.reservation-timeout-minutes} is cancelled and a release
 * is requested — safe even if Inventory DID reserve and the reply was simply
 * lost, because release reads what was actually reserved, and a reservation
 * arriving after this point is released again by OrderSagaServiceImpl.
 * <p>
 * Deliberately NOT applied to PAYMENT_PENDING/PAYMENT_PROCESSING: money may be
 * in flight there, and stock must not be released until Payment Service has
 * determined the outcome (its own reconciliation job handles that side).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationTimeoutJob {

    private final OrderRepository orders;
    private final OutboxService outbox;

    @Value("${order.reservation-timeout-minutes:15}")
    private long timeoutMinutes;

    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    @Transactional
    public void expireStaleReservations() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(timeoutMinutes);
        List<Order> stale = orders.findTop100ByStatusAndUpdatedAtBefore(OrderStatus.STOCK_RESERVATION_PENDING, cutoff);
        for (Order order : stale) {
            order.setStatus(OrderStatus.CANCELLATION_PENDING);
            order.setCancelReason("Timed out waiting for stock reservation");
            outbox.enqueue(order.getId(), "STOCK_RELEASE_REQUESTED", AppConstants.TOPIC_STOCK_RELEASE_REQUESTED,
                    StockReleaseRequestedEvent.of(order.getId(), "Reservation timed out", order.getCorrelationId()),
                    order.getCorrelationId());
            log.warn("Order {} timed out at STOCK_RESERVATION_PENDING after {} min — cancelling", order.getId(), timeoutMinutes);
        }
    }
}
