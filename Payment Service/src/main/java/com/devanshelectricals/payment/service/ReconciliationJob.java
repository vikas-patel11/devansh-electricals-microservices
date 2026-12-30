package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.EnumSet;

/**
 * Periodically asks the provider about payments stuck at UNKNOWN or PENDING
 * for more than 10 minutes. Only a definitive provider answer moves them
 * (and with it, the order and its reserved stock); "still unknown" leaves
 * them untouched — stock is never released on a guess. Each payment is
 * reconciled in its own transaction (separate bean → no self-invocation).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReconciliationJob {

    private final PaymentRepository payments;
    private final PaymentService paymentService;

    @Scheduled(fixedDelay = 300_000, initialDelay = 120_000)
    public void reconcileStale() {
        // Manual payments are settled by an admin; there is no provider to ask.
        var stale = payments.findTop50ByStatusInAndProviderNotAndUpdatedAtBefore(
                EnumSet.of(PaymentStatus.UNKNOWN, PaymentStatus.PENDING), PaymentProvider.MANUAL,
                LocalDateTime.now().minusMinutes(10));
        for (Payment p : stale) {
            try {
                var result = paymentService.reconcile(p.getId());
                log.info("Auto-reconciled payment {} (orderId={}): {}", p.getId(), p.getOrderId(), result.getStatus());
            } catch (Exception ex) {
                log.warn("Auto-reconciliation failed for payment {}: {}", p.getId(), ex.getMessage());
            }
        }
    }
}
