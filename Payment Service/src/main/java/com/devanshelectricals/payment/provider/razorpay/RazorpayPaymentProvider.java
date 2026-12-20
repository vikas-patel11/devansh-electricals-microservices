package com.devanshelectricals.payment.provider.razorpay;

import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.provider.PaymentGatewayProvider;
import com.devanshelectricals.payment.provider.PaymentInitiationResult;
import com.devanshelectricals.payment.provider.PaymentOutcome;
import com.devanshelectricals.payment.provider.WebhookOutcome;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.TimeoutException;

/**
 * REST integration against Razorpay's own HTTP API (no SDK dependency —
 * their API is plain REST with HTTP Basic auth, so a small WebClient wrapper
 * is enough). Active only when {@code razorpay.key-id} is configured.
 * <p>
 * <b>This adapter has not been exercised against a live Razorpay account</b>
 * — no credentials were available in this environment. The request/response
 * shapes follow Razorpay's published API docs as of this writing; verify
 * against a sandbox account before relying on it, in particular the exact
 * webhook payload field paths in {@link #parseWebhook}.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "payment.provider", havingValue = "razorpay")
public class RazorpayPaymentProvider implements PaymentGatewayProvider {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;
    private final String webhookSecret;

    public RazorpayPaymentProvider(WebClient.Builder webClientBuilder,
                                    ObjectMapper objectMapper,
                                    @Value("${razorpay.key-id}") String keyId,
                                    @Value("${razorpay.key-secret}") String keySecret,
                                    @Value("${razorpay.webhook-secret:}") String webhookSecret) {
        this.objectMapper = objectMapper;
        this.webhookSecret = webhookSecret;
        this.webClient = webClientBuilder
                .baseUrl("https://api.razorpay.com/v1")
                .defaultHeaders(headers -> headers.setBasicAuth(keyId, keySecret))
                .build();
    }

    @Override
    public PaymentProvider getProviderType() {
        return PaymentProvider.RAZORPAY;
    }

    @Override
    public PaymentInitiationResult initiatePayment(Payment payment) {
        try {
            // Razorpay amounts are in the smallest currency unit (paise for INR).
            long amountInPaise = payment.getAmount().movePointRight(2).longValueExact();

            JsonNode response = webClient.post()
                    .uri("/orders")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of(
                            "amount", amountInPaise,
                            "currency", "INR",
                            "receipt", payment.getOrderNumber(),
                            "notes", Map.of("orderId", String.valueOf(payment.getOrderId()))
                    ))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(10));

            if (response == null || !response.has("id")) {
                return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, null, null, "Empty response creating Razorpay order");
            }
            String razorpayOrderId = response.get("id").asText();
            log.info("Razorpay order created: orderId={}, razorpayOrderId={}", payment.getOrderId(), razorpayOrderId);
            // PENDING: the customer still has to complete payment on Razorpay's
            // checkout; the outcome arrives later via the webhook.
            return new PaymentInitiationResult(PaymentOutcome.PENDING, null, razorpayOrderId, null);

        } catch (WebClientResponseException ex) {
            log.error("Razorpay order creation rejected for orderId={}: {}", payment.getOrderId(), ex.getResponseBodyAsString());
            return new PaymentInitiationResult(PaymentOutcome.FAILED, null, null, "Razorpay rejected the request: " + ex.getStatusCode());
        } catch (Exception ex) {
            boolean looksLikeTimeout = ex instanceof TimeoutException
                    || ex.getCause() instanceof SocketTimeoutException
                    || (ex.getMessage() != null && ex.getMessage().toLowerCase().contains("timeout"));
            if (looksLikeTimeout) {
                // We genuinely don't know if Razorpay created the order or not —
                // never report FAILED for a timeout. Reconciliation (checkStatus)
                // resolves this later.
                log.error("Razorpay order creation timed out for orderId={} — outcome UNKNOWN, needs reconciliation", payment.getOrderId(), ex);
                return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, null, null, "Timed out contacting Razorpay");
            }
            log.error("Razorpay order creation failed for orderId={}", payment.getOrderId(), ex);
            return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, null, null, ex.getMessage());
        }
    }

    @Override
    public boolean verifySignature(String rawPayload, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank() || signatureHeader == null) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] computed = mac.doFinal(rawPayload.getBytes(StandardCharsets.UTF_8));
            String computedHex = HexFormat.of().formatHex(computed);
            // Constant-time-ish comparison to avoid leaking timing info about where the mismatch is.
            return MessageDigest.isEqual(computedHex.getBytes(StandardCharsets.UTF_8), signatureHeader.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | java.security.InvalidKeyException e) {
            log.error("Could not verify Razorpay webhook signature", e);
            return false;
        }
    }

    @Override
    public WebhookOutcome parseWebhook(String rawPayload, String eventIdHeader) {
        try {
            JsonNode root = objectMapper.readTree(rawPayload);
            String event = root.path("event").asText();
            JsonNode paymentEntity = root.path("payload").path("payment").path("entity");

            String providerPaymentId = paymentEntity.path("id").asText(null);
            String providerOrderId = paymentEntity.path("order_id").asText(null);

            PaymentOutcome outcome;
            String failureReason = null;
            switch (event) {
                case "payment.captured" -> outcome = PaymentOutcome.SUCCESS;
                case "payment.failed" -> {
                    outcome = PaymentOutcome.FAILED;
                    failureReason = paymentEntity.path("error_description").asText("Payment failed");
                }
                case "payment.authorized" -> outcome = PaymentOutcome.PENDING; // authorized but not yet captured
                default -> {
                    log.warn("Unhandled Razorpay webhook event type: {}", event);
                    outcome = PaymentOutcome.UNKNOWN;
                }
            }

            String dedupId = (eventIdHeader != null && !eventIdHeader.isBlank()) ? eventIdHeader : sha256(rawPayload);
            return new WebhookOutcome(dedupId, providerPaymentId, providerOrderId, outcome, failureReason);

        } catch (Exception ex) {
            log.error("Could not parse Razorpay webhook payload", ex);
            return new WebhookOutcome(sha256(rawPayload), null, null, PaymentOutcome.UNKNOWN, "Unparseable webhook payload");
        }
    }

    @Override
    public PaymentInitiationResult checkStatus(Payment payment) {
        if (payment.getProviderPaymentId() == null) {
            return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, null, payment.getProviderOrderId(), "No provider payment id recorded yet");
        }
        try {
            JsonNode response = webClient.get()
                    .uri("/payments/{id}", payment.getProviderPaymentId())
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(10));

            if (response == null) {
                return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, payment.getProviderPaymentId(), payment.getProviderOrderId(), "Empty reconciliation response");
            }
            String status = response.path("status").asText();
            PaymentOutcome outcome = switch (status) {
                case "captured" -> PaymentOutcome.SUCCESS;
                case "failed" -> PaymentOutcome.FAILED;
                case "authorized", "created" -> PaymentOutcome.PENDING;
                default -> PaymentOutcome.UNKNOWN;
            };
            return new PaymentInitiationResult(outcome, payment.getProviderPaymentId(), payment.getProviderOrderId(), null);

        } catch (Exception ex) {
            log.error("Razorpay reconciliation check failed for paymentId={}", payment.getId(), ex);
            return new PaymentInitiationResult(PaymentOutcome.UNKNOWN, payment.getProviderPaymentId(), payment.getProviderOrderId(), ex.getMessage());
        }
    }

    @Override
    public com.devanshelectricals.payment.provider.RefundResult refund(Payment payment, java.math.BigDecimal amount) {
        if (payment.getProviderPaymentId() == null) {
            return new com.devanshelectricals.payment.provider.RefundResult(PaymentOutcome.FAILED, null, "No captured Razorpay payment id to refund");
        }
        try {
            JsonNode response = webClient.post()
                    .uri("/payments/{id}/refund", payment.getProviderPaymentId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("amount", amount.movePointRight(2).longValueExact()))
                    .retrieve()
                    .bodyToMono(JsonNode.class)
                    .block(Duration.ofSeconds(10));
            if (response == null || !response.has("id")) {
                return new com.devanshelectricals.payment.provider.RefundResult(PaymentOutcome.UNKNOWN, null, "Empty refund response");
            }
            // Razorpay refunds are "processed" asynchronously; treat creation as PENDING-to-success.
            String status = response.path("status").asText();
            PaymentOutcome outcome = "processed".equals(status) ? PaymentOutcome.SUCCESS : PaymentOutcome.PENDING;
            return new com.devanshelectricals.payment.provider.RefundResult(outcome, response.get("id").asText(), null);
        } catch (WebClientResponseException ex) {
            return new com.devanshelectricals.payment.provider.RefundResult(PaymentOutcome.FAILED, null, "Razorpay rejected refund: " + ex.getStatusCode());
        } catch (Exception ex) {
            log.error("Razorpay refund call failed for paymentId={}", payment.getId(), ex);
            return new com.devanshelectricals.payment.provider.RefundResult(PaymentOutcome.UNKNOWN, null, ex.getMessage());
        }
    }

    private String sha256(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
