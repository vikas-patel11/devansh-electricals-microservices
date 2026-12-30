package com.devanshelectricals.payment.service.impl;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.kafka.event.*;
import com.devanshelectricals.payment.dto.PaymentResponse;
import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.entity.PaymentHistory;
import com.devanshelectricals.payment.entity.ProcessedWebhook;
import com.devanshelectricals.payment.entity.Refund;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.event.PaymentEventPublisher;
import com.devanshelectricals.payment.provider.*;
import com.devanshelectricals.payment.repository.PaymentHistoryRepository;
import com.devanshelectricals.payment.repository.PaymentRepository;
import com.devanshelectricals.payment.repository.ProcessedWebhookRepository;
import com.devanshelectricals.payment.repository.RefundRepository;
import com.devanshelectricals.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PaymentServiceImpl implements PaymentService {

    /** Once a payment reaches one of these, no later webhook/reconciliation can move it — guards against out-of-order delivery. */
    private static final Set<PaymentStatus> TERMINAL = EnumSet.of(
            PaymentStatus.SUCCESS, PaymentStatus.FAILED, PaymentStatus.REFUND_PENDING, PaymentStatus.REFUNDED);

    private final PaymentRepository payments;
    private final PaymentHistoryRepository history;
    private final RefundRepository refunds;
    private final ProcessedWebhookRepository processedWebhooks;
    private final PaymentGatewayProvider provider;
    private final PaymentEventPublisher publisher;

    // ───────────────────────────────────────────────────────────── initiation

    @Override
    public void startPayment(Long orderId, String orderNumber, Long userId, BigDecimal amount, PaymentMethod method,
                             String correlationId) {
        Optional<Payment> existing = payments.findByOrderId(orderId);
        if (existing.isPresent()) {
            // One payment per order. A re-request (e.g. Order Service's outbox
            // retried a send that actually did go out) must not charge twice.
            log.info("Payment already exists for orderId={} (status={}), not starting another", orderId, existing.get().getStatus());
            return;
        }

        // Cash never goes through a gateway, whichever one is configured.
        boolean cash = method == PaymentMethod.COD;
        Payment payment = payments.save(Payment.builder()
                .orderId(orderId)
                .orderNumber(orderNumber)
                .userId(userId)
                .amount(amount)
                .status(PaymentStatus.INITIATED)
                .provider(cash ? PaymentProvider.MANUAL : provider.getProviderType())
                .paymentMethod(method)
                .correlationId(correlationId)
                .attempts(1)
                .build());
        record(payment, PaymentStatus.INITIATED, "PAYMENT_REQUESTED", "Payment requested by Order Service");

        if (cash) {
            applyOutcome(payment, PaymentOutcome.PENDING, null, "INITIATION");
            return;
        }
        PaymentInitiationResult result = provider.initiatePayment(payment);
        if (result.providerPaymentId() != null) payment.setProviderPaymentId(result.providerPaymentId());
        if (result.providerOrderId() != null) payment.setProviderOrderId(result.providerOrderId());

        applyOutcome(payment, result.outcome(), result.failureReason(), "INITIATION");
    }

    // ──────────────────────────────────────────────────────────────── webhook

    @Override
    public void handleWebhook(String rawPayload, String signatureHeader, String eventIdHeader) {
        if (!provider.verifySignature(rawPayload, signatureHeader)) {
            log.warn("Rejected webhook with invalid signature");
            throw new UnauthorizedException("Invalid webhook signature");
        }

        WebhookOutcome outcome = provider.parseWebhook(rawPayload, eventIdHeader);

        if (processedWebhooks.existsByProviderEventId(outcome.providerEventId())) {
            log.info("Duplicate webhook ignored: providerEventId={}", outcome.providerEventId());
            return;
        }
        try {
            processedWebhooks.saveAndFlush(new ProcessedWebhook(outcome.providerEventId()));
        } catch (DataIntegrityViolationException ex) {
            log.info("Concurrent duplicate webhook ignored: providerEventId={}", outcome.providerEventId());
            return;
        }

        Payment payment = findForWebhook(outcome)
                .orElse(null);
        if (payment == null) {
            // Unknown to us — log and acknowledge, so the provider stops retrying something we can never match.
            log.warn("Webhook for unknown payment: providerPaymentId={}, providerOrderId={}",
                    outcome.providerPaymentId(), outcome.providerOrderId());
            return;
        }
        if (outcome.providerPaymentId() != null && payment.getProviderPaymentId() == null) {
            payment.setProviderPaymentId(outcome.providerPaymentId());
        }
        applyOutcome(payment, outcome.outcome(), outcome.failureReason(), "WEBHOOK");
    }

    // ───────────────────────────────────────────────────────── reconciliation

    @Override
    public PaymentResponse reconcile(Long paymentId) {
        Payment payment = payment(paymentId);
        if (TERMINAL.contains(payment.getStatus()) || payment.getProvider() == PaymentProvider.MANUAL) {
            return toResponse(payment); // nothing to reconcile
        }
        PaymentInitiationResult result = provider.checkStatus(payment);
        payment.setAttempts(payment.getAttempts() + 1);
        applyOutcome(payment, result.outcome(), result.failureReason(), "RECONCILIATION");
        return toResponse(payment);
    }

    // ──────────────────────────────────────────────────────── manual payments

    @Override
    public PaymentResponse confirmReceived(Long paymentId) {
        Payment payment = pendingManual(paymentId);
        applyOutcome(payment, PaymentOutcome.SUCCESS, null, "MANUAL");
        return toResponse(payment);
    }

    @Override
    public PaymentResponse rejectUnreceived(Long paymentId) {
        Payment payment = pendingManual(paymentId);
        if (payment.getCodAcceptedAt() != null) {
            throw new ConflictException("This cash-on-delivery order is already accepted — cancel the order instead");
        }
        applyOutcome(payment, PaymentOutcome.FAILED, "Payment was not received", "MANUAL");
        return toResponse(payment);
    }

    @Override
    public PaymentResponse acceptCashOnDelivery(Long paymentId) {
        Payment payment = pendingManual(paymentId);
        if (payment.getPaymentMethod() != PaymentMethod.COD || payment.getCodAcceptedAt() != null) {
            throw new ConflictException("Only a new cash-on-delivery order can be accepted");
        }
        payment.setCodAcceptedAt(LocalDateTime.now());
        record(payment, PaymentStatus.PENDING, "MANUAL", "Cash-on-delivery order accepted");
        // Order Service confirms the order on this event; the payment itself stays PENDING until the cash arrives.
        publisher.publishAfterCommit(AppConstants.TOPIC_PAYMENT_SUCCEEDED, payment.getOrderId(),
                PaymentSucceededEvent.of(payment.getOrderId(), payment.getId(), payment.getAmount(),
                        null, payment.getCorrelationId()));
        return toResponse(payment);
    }

    @Override
    public PaymentResponse markRefunded(Long paymentId) {
        Payment payment = payment(paymentId);
        if (payment.getStatus() != PaymentStatus.REFUND_PENDING || payment.getProvider() == PaymentProvider.RAZORPAY) {
            throw new ConflictException("There is no manual refund waiting on this payment");
        }
        BigDecimal amount = BigDecimal.ZERO;
        for (Refund refund : refunds.findByPaymentId(paymentId)) {
            if (!"PENDING".equals(refund.getStatus())) continue;
            refund.setStatus("SUCCESS");
            refund.setCompletedAt(LocalDateTime.now());
            amount = amount.add(refund.getAmount());
        }
        completeRefund(payment, amount, "Refund sent by the shop", payment.getCorrelationId());
        return toResponse(payment);
    }

    private Payment pendingManual(Long paymentId) {
        Payment payment = payment(paymentId);
        if (payment.getProvider() != PaymentProvider.MANUAL || payment.getStatus() != PaymentStatus.PENDING) {
            throw new ConflictException("Only a pending manual payment can be updated (current status: " + payment.getStatus() + ")");
        }
        return payment;
    }

    // ───────────────────────────────────────────────────────────────── refund

    @Override
    public PaymentResponse refund(Long paymentId, BigDecimal amount, String reason, String correlationId) {
        Payment payment = payment(paymentId);
        doRefund(payment, amount, reason, correlationId != null ? correlationId : payment.getCorrelationId());
        return toResponse(payment);
    }

    @Override
    public void refundForOrder(Long orderId, BigDecimal amount, String reason, String correlationId) {
        Optional<Payment> payment = payments.findByOrderId(orderId);
        if (payment.isEmpty()) {
            log.info("Refund requested for orderId={} but no payment exists — nothing to refund", orderId);
            return;
        }
        Payment found = payment.get();
        if (found.getPaymentMethod() == PaymentMethod.COD && found.getStatus() == PaymentStatus.PENDING) {
            found.setStatus(PaymentStatus.FAILED);
            found.setFailureReason("Order cancelled before cash was collected");
            record(found, PaymentStatus.FAILED, "MANUAL", found.getFailureReason());
            return;
        }
        if (found.getStatus() != PaymentStatus.SUCCESS) {
            log.info("Refund requested for orderId={} but payment is {} — nothing captured to refund", orderId, found.getStatus());
            return;
        }
        doRefund(found, amount, reason, correlationId);
    }

    private void doRefund(Payment payment, BigDecimal requested, String reason, String correlationId) {
        if (payment.getStatus() != PaymentStatus.SUCCESS) {
            throw new ConflictException("Only a successful payment can be refunded (current status: " + payment.getStatus() + ")");
        }
        BigDecimal amount = requested != null ? requested : payment.getAmount();
        if (amount.compareTo(payment.getAmount()) > 0) {
            throw new BadRequestException("Refund amount cannot exceed the payment amount");
        }

        payment.setStatus(PaymentStatus.REFUND_PENDING);
        record(payment, PaymentStatus.REFUND_PENDING, "REFUND", "Refund of " + amount + " requested: " + reason);

        RefundResult result = payment.getProvider() == PaymentProvider.MANUAL
                ? new RefundResult(PaymentOutcome.PENDING, null, null)
                : provider.refund(payment, amount);
        Refund refund = refunds.save(Refund.builder()
                .paymentId(payment.getId())
                .orderId(payment.getOrderId())
                .amount(amount)
                .reason(reason)
                .providerRefundId(result.providerRefundId())
                .status(switch (result.outcome()) {
                    case SUCCESS -> "SUCCESS";
                    case FAILED -> "FAILED";
                    default -> "PENDING";
                })
                .correlationId(correlationId)
                .build());

        switch (result.outcome()) {
            case SUCCESS -> completeRefund(payment, amount, "Refund " + refund.getProviderRefundId() + " completed", correlationId);
            case FAILED -> {
                // The money was never returned — the payment is still captured.
                payment.setStatus(PaymentStatus.SUCCESS);
                record(payment, PaymentStatus.SUCCESS, "REFUND", "Refund failed: " + result.failureReason());
                publisher.publishAfterCommit(AppConstants.TOPIC_REFUND_COMPLETED, payment.getOrderId(),
                        RefundCompletedEvent.of(payment.getOrderId(), payment.getId(), amount, false, correlationId));
            }
            default -> log.info("Refund for paymentId={} is still processing at the provider — stays REFUND_PENDING", payment.getId());
        }
    }

    private void completeRefund(Payment payment, BigDecimal amount, String detail, String correlationId) {
        payment.setStatus(PaymentStatus.REFUNDED);
        record(payment, PaymentStatus.REFUNDED, "REFUND", detail);
        publisher.publishAfterCommit(AppConstants.TOPIC_REFUND_COMPLETED, payment.getOrderId(),
                RefundCompletedEvent.of(payment.getOrderId(), payment.getId(), amount, true, correlationId));
        notifyCustomer(payment, "REFUND_COMPLETED", Map.of("orderNumber", payment.getOrderNumber(), "amount", amount.toString()));
    }

    // ────────────────────────────────────────────────────────────── queries

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getForOrder(Long orderId, Long requestingUserId, boolean isAdmin) {
        Payment payment = payments.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment", "orderId", orderId));
        if (!isAdmin && !payment.getUserId().equals(requestingUserId)) {
            // Same 404 as "doesn't exist" — never confirm another customer's order id is real.
            throw new ResourceNotFoundException("Payment", "orderId", orderId);
        }
        return toResponse(payment);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResponse getById(Long paymentId) {
        return toResponse(payment(paymentId));
    }

    // ───────────────────────────────────────────────────────────────── core

    /**
     * The single place payment status changes and saga events are published.
     * Terminal statuses are never overwritten, so a late or out-of-order
     * webhook (e.g. "failed" arriving after "captured") can't flip a settled
     * payment. UNKNOWN publishes nothing — Order Service keeps the order at
     * PAYMENT_PENDING and the stock stays reserved until reconciliation
     * determines the real outcome.
     */
    private void applyOutcome(Payment payment, PaymentOutcome outcome, String reason, String source) {
        if (TERMINAL.contains(payment.getStatus())) {
            log.warn("Ignoring {} outcome {} for paymentId={}: already terminal at {}",
                    source, outcome, payment.getId(), payment.getStatus());
            return;
        }
        switch (outcome) {
            case SUCCESS -> {
                payment.setStatus(PaymentStatus.SUCCESS);
                payment.setFailureReason(null);
                record(payment, PaymentStatus.SUCCESS, source, "Payment captured");
                publisher.publishAfterCommit(AppConstants.TOPIC_PAYMENT_SUCCEEDED, payment.getOrderId(),
                        PaymentSucceededEvent.of(payment.getOrderId(), payment.getId(), payment.getAmount(),
                                payment.getProviderPaymentId(), payment.getCorrelationId()));
            }
            case FAILED -> {
                payment.setStatus(PaymentStatus.FAILED);
                payment.setFailureReason(reason);
                record(payment, PaymentStatus.FAILED, source, reason);
                publisher.publishAfterCommit(AppConstants.TOPIC_PAYMENT_FAILED, payment.getOrderId(),
                        PaymentFailedEvent.of(payment.getOrderId(), payment.getId(),
                                reason != null ? reason : "Payment failed", payment.getCorrelationId()));
            }
            case PENDING -> {
                if (payment.getStatus() != PaymentStatus.PENDING) {
                    payment.setStatus(PaymentStatus.PENDING);
                    record(payment, PaymentStatus.PENDING, source, "Awaiting customer payment");
                    publisher.publishAfterCommit(AppConstants.TOPIC_PAYMENT_INITIATED, payment.getOrderId(),
                            PaymentInitiatedEvent.of(payment.getOrderId(), payment.getId(), payment.getAmount(), payment.getCorrelationId()));
                }
            }
            case UNKNOWN -> {
                payment.setStatus(PaymentStatus.UNKNOWN);
                payment.setFailureReason(reason);
                record(payment, PaymentStatus.UNKNOWN, source, "Outcome unknown, needs reconciliation: " + reason);
                log.warn("Payment {} for orderId={} is UNKNOWN — needs reconciliation", payment.getId(), payment.getOrderId());
            }
        }
    }

    private Optional<Payment> findForWebhook(WebhookOutcome outcome) {
        if (outcome.providerPaymentId() != null) {
            Optional<Payment> byPayment = payments.findByProviderPaymentId(outcome.providerPaymentId());
            if (byPayment.isPresent()) return byPayment;
        }
        if (outcome.providerOrderId() != null) {
            return payments.findByProviderOrderId(outcome.providerOrderId());
        }
        return Optional.empty();
    }

    private void notifyCustomer(Payment payment, String templateKey, Map<String, String> params) {
        publisher.publishAfterCommit(AppConstants.TOPIC_NOTIFICATION_REQUESTED, payment.getOrderId(),
                NotificationRequestedEvent.of(payment.getUserId(), null, "EMAIL", templateKey, params, payment.getCorrelationId()));
    }

    private void record(Payment payment, PaymentStatus status, String source, String detail) {
        history.save(PaymentHistory.builder()
                .paymentId(payment.getId())
                .status(status)
                .source(source)
                .detail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail)
                .build());
    }

    private Payment payment(Long id) {
        return payments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment", "id", id));
    }

    private PaymentResponse toResponse(Payment p) {
        return PaymentResponse.builder()
                .id(p.getId())
                .orderId(p.getOrderId())
                .orderNumber(p.getOrderNumber())
                .amount(p.getAmount())
                .status(p.getStatus().name())
                .provider(p.getProvider().name())
                .paymentMethod(p.getPaymentMethod() == null ? null : p.getPaymentMethod().name())
                .codAccepted(p.getCodAcceptedAt() != null)
                .providerPaymentId(p.getProviderPaymentId())
                .providerOrderId(p.getProviderOrderId())
                .attempts(p.getAttempts())
                .failureReason(p.getFailureReason())
                .history(history.findByPaymentIdOrderByCreatedAtAsc(p.getId()).stream()
                        .map(h -> PaymentResponse.HistoryEntry.builder()
                                .status(h.getStatus().name()).source(h.getSource()).detail(h.getDetail()).at(h.getCreatedAt())
                                .build())
                        .toList())
                .refunds(refunds.findByPaymentId(p.getId()).stream()
                        .map(r -> PaymentResponse.RefundEntry.builder()
                                .id(r.getId()).amount(r.getAmount()).status(r.getStatus()).reason(r.getReason()).createdAt(r.getCreatedAt())
                                .build())
                        .toList())
                .createdAt(p.getCreatedAt())
                .build();
    }
}
