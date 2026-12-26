package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.enums.InvoiceType;
import com.devanshelectricals.rental.enums.RentDueTiming;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A monthly rent invoice or a one-off charge. The unique key on
 * (lease, period month, type) makes monthly generation idempotent: the job
 * can run any number of times and each lease gets one rent invoice a month.
 */
@Entity
@Table(name = "rental_invoices",
        uniqueConstraints = @UniqueConstraint(name = "uk_invoice_lease_month_type", columnNames = {"lease_id", "period_month", "type"}),
        indexes = {
                @Index(name = "idx_invoice_status_due", columnList = "status, due_date"),
                @Index(name = "idx_invoice_tenant", columnList = "tenant_id"),
                @Index(name = "idx_invoice_unit", columnList = "unit_id")
        })
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RentInvoice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set right after insert from the id, e.g. RI-2026-000034. */
    @Column(unique = true, length = 30)
    private String invoiceNumber;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    /** Denormalised from the lease for reporting queries. */
    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(name = "unit_id", nullable = false)
    private Long unitId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private InvoiceType type;

    /** yyyy-MM for RENT invoices; null for one-off charges. */
    @Column(name = "period_month", length = 7)
    private String periodMonth;

    private LocalDate periodStart;
    private LocalDate periodEnd;

    /** Timing used when this invoice was generated; null for legacy invoices. */
    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RentDueTiming rentDueTiming;

    @Column(nullable = false, length = 200)
    private String description;

    @Column(nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    /** Rent or charge amount before GST. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal baseAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal gstAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal lateFee = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal waivedAmount = BigDecimal.ZERO;

    /** base + GST + late fee − waived. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private InvoiceStatus status = InvoiceStatus.DUE;

    private boolean lateFeeApplied;

    @Column(length = 500)
    private String notes;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public BigDecimal balance() {
        return status == InvoiceStatus.CANCELLED ? BigDecimal.ZERO : totalAmount.subtract(paidAmount);
    }

    public boolean isOpen() {
        return status != InvoiceStatus.CANCELLED && balance().signum() > 0;
    }

    public void recalculateTotal() {
        totalAmount = baseAmount.add(gstAmount).add(lateFee).subtract(waivedAmount);
    }
}
