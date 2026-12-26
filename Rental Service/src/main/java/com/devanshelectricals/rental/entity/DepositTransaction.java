package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.DepositTxnType;
import com.devanshelectricals.rental.enums.PaymentMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One movement of a lease's security deposit. Amount is always positive; the type gives the direction. */
@Entity
@Table(name = "rental_deposit_transactions", indexes = @Index(name = "idx_deposit_lease", columnList = "lease_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DepositTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DepositTxnType type;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    /** Historical receipts may have an unknown transaction date. */
    @Column
    private LocalDate txnDate;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PaymentMode mode;

    @Column(length = 100)
    private String reference;

    @Column(length = 300)
    private String note;

    /** For ADJUSTED_TO_RENT: the DEPOSIT_ADJUSTMENT payment it created. */
    private Long paymentId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public boolean isInflow() {
        return type == DepositTxnType.RECEIVED || type == DepositTxnType.TRANSFER_IN;
    }

    public BigDecimal signedAmount() {
        return isInflow() ? amount : amount.negate();
    }
}
