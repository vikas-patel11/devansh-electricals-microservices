package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "cash_days", uniqueConstraints = @UniqueConstraint(name = "uk_cash_day_date", columnNames = "business_date"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CashDay {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "business_date", nullable = false)
    private LocalDate businessDate;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal openingCash;

    @Column(precision = 14, scale = 2)
    private BigDecimal countedCash;

    @Column(length = 1000)
    private String note;

    private Long updatedBy;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
