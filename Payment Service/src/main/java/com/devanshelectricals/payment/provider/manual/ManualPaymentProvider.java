package com.devanshelectricals.payment.provider.manual;

import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.provider.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * No gateway: the customer pays the shop directly (UPI QR or cash), so every
 * payment and refund stays pending until an admin confirms the money moved.
 */
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "manual")
public class ManualPaymentProvider implements PaymentGatewayProvider {

    @Override
    public PaymentProvider getProviderType() {
        return PaymentProvider.MANUAL;
    }

    @Override
    public PaymentInitiationResult initiatePayment(Payment payment) {
        return new PaymentInitiationResult(PaymentOutcome.PENDING, null, null, null);
    }

    @Override
    public boolean verifySignature(String rawPayload, String signatureHeader) {
        return false;
    }

    @Override
    public WebhookOutcome parseWebhook(String rawPayload, String eventIdHeader) {
        throw new UnsupportedOperationException("Manual payments have no webhooks");
    }

    @Override
    public PaymentInitiationResult checkStatus(Payment payment) {
        return new PaymentInitiationResult(PaymentOutcome.PENDING, null, null, null);
    }

    @Override
    public RefundResult refund(Payment payment, BigDecimal amount) {
        return new RefundResult(PaymentOutcome.PENDING, null, null);
    }
}
