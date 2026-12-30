package com.devanshelectricals.payment.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "refunds")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Refund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long paymentId;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** PENDING / SUCCESS / FAILED — deliberately a plain string, not PaymentStatus, since a refund's own lifecycle is simpler than a payment's. */
    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "PENDING";

    private String providerRefundId;

    /** When a manual refund was actually sent; null means it completed (or not) at {@code createdAt}. */
    private LocalDateTime completedAt;

    @Column(length = 255)
    private String reason;

    @Column(nullable = false, length = 36)
    private String correlationId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
