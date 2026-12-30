package com.devanshelectricals.payment.controller;

import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.payment.dto.PaymentResponse;
import com.devanshelectricals.payment.dto.RefundRequest;
import com.devanshelectricals.payment.service.PaymentService;
import com.devanshelectricals.payment.service.DailyPaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Payments", description = "Payment status, provider webhooks, reconciliation and refunds")
public class PaymentController {

    private final PaymentService paymentService;
    private final DailyPaymentService dailyPayments;

    @GetMapping(value = "/admin/daily", produces = MediaType.APPLICATION_JSON_VALUE)
    public ApiResponse<DailyPaymentService.Summary> daily(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success("Daily online payments", dailyPayments.summary(date));
    }

    /**
     * Provider callback. Public at the security layer on purpose — it is
     * authenticated by the HMAC signature instead, verified before anything
     * else happens. The raw body is taken as a String because the signature
     * is computed over the exact bytes sent; re-serializing a parsed object
     * would break it.
     */
    @PostMapping(value = "/webhook", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Payment provider webhook (signature-verified)")
    public ApiResponse<Void> webhook(@RequestBody String rawPayload,
                                     @RequestHeader(value = "X-Razorpay-Signature", required = false) String signature,
                                     @RequestHeader(value = "X-Razorpay-Event-Id", required = false) String eventId) {
        paymentService.handleWebhook(rawPayload, signature, eventId);
        return ApiResponse.success("Webhook processed");
    }

    @GetMapping(value = "/order/{orderId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get the payment for one of my orders", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> getForOrder(HttpServletRequest request, @PathVariable Long orderId) {
        return ApiResponse.success("Payment fetched", paymentService.getForOrder(orderId, userId(request), isAdmin()));
    }

    @GetMapping(value = "/admin/{paymentId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get a payment by id", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> get(@PathVariable Long paymentId) {
        return ApiResponse.success("Payment fetched", paymentService.getById(paymentId));
    }

    @PostMapping(value = "/admin/{paymentId}/reconcile", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Ask the provider for the real status of an UNKNOWN/PENDING payment", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> reconcile(@PathVariable Long paymentId) {
        log.info("Admin reconcile: paymentId={}", paymentId);
        return ApiResponse.success("Payment reconciled", paymentService.reconcile(paymentId));
    }

    @PostMapping(value = "/admin/{paymentId}/refund", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Refund a successful payment (full or partial)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> refund(@PathVariable Long paymentId, @Valid @RequestBody RefundRequest body) {
        log.info("Admin refund: paymentId={}, amount={}", paymentId, body.getAmount());
        return ApiResponse.success("Refund processed", paymentService.refund(paymentId, body.getAmount(), body.getReason(), null));
    }

    @PostMapping(value = "/admin/{paymentId}/confirm", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Confirm that a manual payment was received", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> confirm(@PathVariable Long paymentId) {
        log.info("Admin confirm payment: paymentId={}", paymentId);
        return ApiResponse.success("Payment confirmed", paymentService.confirmReceived(paymentId));
    }

    @PostMapping(value = "/admin/{paymentId}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Reject a manual payment that never arrived", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> reject(@PathVariable Long paymentId) {
        log.info("Admin reject payment: paymentId={}", paymentId);
        return ApiResponse.success("Payment rejected", paymentService.rejectUnreceived(paymentId));
    }

    @PostMapping(value = "/admin/{paymentId}/accept-cod", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Accept a cash-on-delivery order for shipping", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> acceptCod(@PathVariable Long paymentId) {
        log.info("Admin accept COD: paymentId={}", paymentId);
        return ApiResponse.success("Order accepted", paymentService.acceptCashOnDelivery(paymentId));
    }

    @PostMapping(value = "/admin/{paymentId}/mark-refunded", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Record that a pending manual refund was sent", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PaymentResponse> markRefunded(@PathVariable Long paymentId) {
        log.info("Admin mark refunded: paymentId={}", paymentId);
        return ApiResponse.success("Refund recorded", paymentService.markRefunded(paymentId));
    }

    private Long userId(HttpServletRequest request) {
        Object userId = request.getAttribute("userId");
        if (userId == null) {
            throw new UnauthorizedException("A valid access token is required.");
        }
        return (Long) userId;
    }

    private boolean isAdmin() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
