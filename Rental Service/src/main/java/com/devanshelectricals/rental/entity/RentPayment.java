package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.PaymentMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Money received from a tenant. It is allocated to that lease's open invoices,
 * oldest first; anything left over is an advance that the next invoices use up
 * automatically.
 */
@Entity
@Table(name = "rental_payments", indexes = {
        @Index(name = "idx_payment_lease", columnList = "lease_id"),
        @Index(name = "idx_payment_received", columnList = "received_on")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RentPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set right after insert from the id, e.g. RR-2026-000045. */
    @Column(unique = true, length = 30)
    private String receiptNumber;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal allocatedAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMode mode;

    @Column(name = "received_on", nullable = false)
    private LocalDate receivedOn;

    /** UPI ref, cheque number, bank UTR, TDS certificate number. */
    @Column(length = 100)
    private String reference;

    @Column(length = 300)
    private String note;

    private boolean voided;

    @Column(length = 300)
    private String voidReason;

    private LocalDateTime voidedAt;

    @Column(length = 160)
    private String recordedBy;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public BigDecimal unallocated() {
        return voided ? BigDecimal.ZERO : amount.subtract(allocatedAmount);
    }
}
