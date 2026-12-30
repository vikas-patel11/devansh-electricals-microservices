package com.devanshelectricals.payment.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class PaymentResponse {
    private Long id;
    private Long orderId;
    private String orderNumber;
    private BigDecimal amount;
    private String status;
    private String provider;
    private String paymentMethod;
    private boolean codAccepted;
    private String providerPaymentId;
    /** Razorpay order id — the storefront hands this to Razorpay Checkout to collect payment. Null for MOCK. */
    private String providerOrderId;
    private int attempts;
    private String failureReason;
    private List<HistoryEntry> history;
    private List<RefundEntry> refunds;
    private LocalDateTime createdAt;

    @Data
    @Builder
    public static class HistoryEntry {
        private String status;
        private String source;
        private String detail;
        private LocalDateTime at;
    }

    @Data
    @Builder
    public static class RefundEntry {
        private Long id;
        private BigDecimal amount;
        private String status;
        private String reason;
        private LocalDateTime createdAt;
    }
}
