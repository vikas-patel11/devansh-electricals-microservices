package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.LateFeeType;
import com.devanshelectricals.rental.enums.LeaseStatus;
import com.devanshelectricals.rental.enums.RentDueTiming;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** A rent agreement between the owner and one tenant for one unit. */
@Entity
@Table(name = "rental_leases", indexes = {
        @Index(name = "idx_lease_unit", columnList = "unit_id"),
        @Index(name = "idx_lease_tenant", columnList = "tenant_id"),
        @Index(name = "idx_lease_status", columnList = "status")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Lease {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Set right after insert from the id, e.g. LSE-000012. */
    @Column(unique = true, length = 30)
    private String leaseNumber;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "unit_id", nullable = false)
    private RentalUnit unit;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private LeaseStatus status = LeaseStatus.DRAFT;

    @Column(nullable = false)
    private LocalDate startDate;

    @Column(nullable = false)
    private LocalDate endDate;

    /** Current monthly rent, before GST. Changes only through rent changes / escalation. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal monthlyRent;

    /** Agreed security deposit. What was actually received is in deposit transactions. */
    @Column(nullable = false, precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal securityDeposit = BigDecimal.ZERO;

    /** Legacy due-day setting retained for API compatibility. */
    @Builder.Default
    private int rentDueDay = 5;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private RentDueTiming rentDueTiming;

    public RentDueTiming getRentDueTiming() {
        return rentDueTiming == null ? RentDueTiming.CYCLE_END : rentDueTiming;
    }

    /** Days after the due date before the invoice counts as overdue and the late fee applies. */
    @Builder.Default
    private int graceDays = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    private LateFeeType lateFeeType = LateFeeType.NONE;

    @Column(precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal lateFeeValue = BigDecimal.ZERO;

    /** Automatic escalation, e.g. 5% every 11 or 12 months. Zero = none. */
    @Column(precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal escalationPercent = BigDecimal.ZERO;

    /** Optional fixed rupee increase, e.g. ₹500 every 11 months. */
    @Column(precision = 12, scale = 2)
    @Builder.Default
    private BigDecimal escalationAmount = BigDecimal.ZERO;

    @Builder.Default
    private int escalationIntervalMonths = 12;

    private LocalDate nextEscalationDate;

    /** GST on rent (commercial premises let by a GST-registered owner). */
    private boolean gstApplicable;

    @Column(precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal gstRatePercent = new BigDecimal("18.00");

    @Builder.Default
    private int lockInMonths = 0;

    @Builder.Default
    private int noticePeriodDays = 30;

    private LocalDate noticeGivenOn;

    /** Planned move-out date once notice is given. Billing stops after it. */
    private LocalDate vacateOn;

    private LocalDate closedOn;

    @Column(length = 300)
    private String closeReason;

    private Long renewedFromLeaseId;
    private Long renewedToLeaseId;

    @Builder.Default
    private boolean remindersEnabled = true;

    @Column(length = 1000)
    private String notes;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public boolean isRunning() {
        return status == LeaseStatus.ACTIVE || status == LeaseStatus.NOTICE;
    }

    /** Last day rent is billed for: the end date, or the planned move-out date if earlier. */
    public LocalDate lastBillableDay() {
        return vacateOn != null && vacateOn.isBefore(endDate) ? vacateOn : endDate;
    }
}
