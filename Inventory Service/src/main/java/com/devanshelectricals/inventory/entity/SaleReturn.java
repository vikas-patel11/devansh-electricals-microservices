package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.RefundMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Items returned from a counter bill (a credit note). Its lines are reversal
 * rows in {@link SaleEntry} with {@code returnId} = this id.
 */
@Entity
@Table(name = "sale_returns", indexes = @Index(name = "idx_return_sale", columnList = "offlineSaleId"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SaleReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Credit note number, e.g. CN/26-27/00003. */
    @Column(unique = true, length = 40)
    private String returnNumber;

    @Column(nullable = false)
    private Long offlineSaleId;

    @Column(nullable = false)
    private LocalDate returnDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RefundMode refundMode;

    @Column(nullable = false)
    private int itemCount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(length = 255)
    private String reason;

    private Long createdBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
