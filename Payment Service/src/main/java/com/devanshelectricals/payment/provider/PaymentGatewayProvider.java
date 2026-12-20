package com.devanshelectricals.payment.provider;

import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;

/**
 * Everything Payment Service needs from a gateway, behind one interface —
 * switching from the mock adapter to a real one (or adding a second real
 * provider later) is a config change, never a change to the service layer
 * that calls this.
 */
public interface PaymentGatewayProvider {

    PaymentProvider getProviderType();

    /** Starts collecting payment for the given amount. May complete synchronously (mock) or stay PENDING until a webhook arrives (Razorpay). */
    PaymentInitiationResult initiatePayment(Payment payment);

    /** True only if the payload's signature was produced with this gateway's actual webhook secret. */
    boolean verifySignature(String rawPayload, String signatureHeader);

    /**
     * @param eventIdHeader the provider's own delivery-id header (e.g. Razorpay's
     *                      {@code X-Razorpay-Event-Id}) — the recommended dedup key
     *                      per the provider's own docs, since the JSON body alone
     *                      isn't guaranteed to carry a stable unique id.
     */
    WebhookOutcome parseWebhook(String rawPayload, String eventIdHeader);

    /** Authoritative status check against the provider itself — used for reconciling a payment stuck at UNKNOWN. */
    PaymentInitiationResult checkStatus(Payment payment);

    /** Refunds (part of) a captured payment. UNKNOWN on timeout — same rule as payments: never assume failure. */
    RefundResult refund(Payment payment, java.math.BigDecimal amount);
}
