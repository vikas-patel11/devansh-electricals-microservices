package com.devanshelectricals.payment.provider.mock;

import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.provider.PaymentGatewayProvider;
import com.devanshelectricals.payment.provider.PaymentInitiationResult;
import com.devanshelectricals.payment.provider.PaymentOutcome;
import com.devanshelectricals.payment.provider.WebhookOutcome;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Local-development adapter — no network call, no real money ever moves.
 * Active whenever Razorpay credentials are NOT configured (the default for
 * this environment, since none were provided). Completes synchronously
 * inside {@link #initiatePayment}, so Payment Service never calls out to its
 * own webhook endpoint for the mock path — there is nothing to verify a
 * signature on.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "mock", matchIfMissing = true)
public class MockPaymentProvider implements PaymentGatewayProvider {

    @Value("${payment.mock.always-succeed:true}")
    private boolean alwaysSucceed;

    @Override
    public PaymentProvider getProviderType() {
        return PaymentProvider.MOCK;
    }

    @Override
    public PaymentInitiationResult initiatePayment(Payment payment) {
        String mockPaymentId = "mock_pay_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        log.info("[MOCK PAYMENT] Simulating payment for orderId={}, amount={}: {}",
                payment.getOrderId(), payment.getAmount(), alwaysSucceed ? "SUCCESS" : "FAILURE (payment.mock.always-succeed=false)");

        if (alwaysSucceed) {
            return new PaymentInitiationResult(PaymentOutcome.SUCCESS, mockPaymentId, null, null);
        }
        return new PaymentInitiationResult(PaymentOutcome.FAILED, mockPaymentId, null, "Simulated failure (mock provider)");
    }

    @Override
    public boolean verifySignature(String rawPayload, String signatureHeader) {
        // The mock provider never sends a webhook — nothing should ever call
        // this for a MOCK payment. Fail closed if something does.
        return false;
    }

    @Override
    public WebhookOutcome parseWebhook(String rawPayload, String eventIdHeader) {
        throw new UnsupportedOperationException("Mock provider does not use webhooks — payments complete synchronously");
    }

    @Override
    public com.devanshelectricals.payment.provider.RefundResult refund(Payment payment, java.math.BigDecimal amount) {
        log.info("[MOCK PAYMENT] Simulating refund of {} for orderId={}", amount, payment.getOrderId());
        return new com.devanshelectricals.payment.provider.RefundResult(PaymentOutcome.SUCCESS,
                "mock_rfnd_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16), null);
    }

    @Override
    public PaymentInitiationResult checkStatus(Payment payment) {
        // Nothing to reconcile — the mock outcome was already final at initiation.
        return new PaymentInitiationResult(
                "SUCCESS".equals(payment.getStatus().name()) ? PaymentOutcome.SUCCESS : PaymentOutcome.FAILED,
                payment.getProviderPaymentId(), payment.getProviderOrderId(), null);
    }
}
