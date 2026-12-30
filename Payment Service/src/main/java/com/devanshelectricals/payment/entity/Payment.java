package com.devanshelectricals.payment.entity;

import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.payment.enums.PaymentProvider;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "payments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false, length = 30)
    private String orderNumber;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private PaymentStatus status = PaymentStatus.INITIATED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentProvider provider;

    /** Null on payments created before checkout offered a choice. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private PaymentMethod paymentMethod;

    /** Set when the shop accepts a cash-on-delivery order; the payment stays PENDING until the cash arrives. */
    private LocalDateTime codAcceptedAt;

    /** The gateway's own identifier for this payment attempt (Razorpay payment id, or a generated mock reference). */
    private String providerPaymentId;

    /** Razorpay's "order" concept — created first, then a payment is made against it. Null for MOCK. */
    private String providerOrderId;

    @Builder.Default
    @Column(nullable = false)
    private int attempts = 0;

    @Column(length = 500)
    private String failureReason;

    @Column(nullable = false, length = 36)
    private String correlationId;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
