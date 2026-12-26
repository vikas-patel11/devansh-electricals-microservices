package com.devanshelectricals.rental.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A scheduled or applied rent change (escalation or manual revision). The
 * billing job applies it on its effective date; billing cycles starting on or
 * after that date use the new rent.
 */
@Entity
@Table(name = "rental_rent_changes", indexes = @Index(name = "idx_rent_change_lease", columnList = "lease_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RentChange {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "lease_id", nullable = false)
    private Lease lease;

    @Column(nullable = false)
    private LocalDate effectiveFrom;

    @Column(precision = 12, scale = 2)
    private BigDecimal oldRent;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal newRent;

    @Column(length = 200)
    private String reason;

    private boolean applied;

    private LocalDateTime appliedAt;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
