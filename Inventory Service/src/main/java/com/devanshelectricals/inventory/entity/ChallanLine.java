package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

/**
 * One item on a challan: either a stocked model (variantId set) or a
 * free-text item (anything else, e.g. "customer's motor for rewinding").
 */
@Entity
@Table(name = "challan_lines")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChallanLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "challan_id", nullable = false)
    private Challan challan;

    /** Null for a free-text item. */
    private Long variantId;

    @Column(length = 80)
    private String sku;

    @Column(nullable = false, length = 300)
    private String description;

    @Column(length = 10)
    private String hsnCode;

    /** Pcs, Mtr, Box, Coil, Kg... */
    @Column(nullable = false, length = 20)
    private String unit;

    /** Decimal so metres/kg work; stocked items must be whole numbers. */
    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal quantity;

    /** Per unit, before GST. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal rate;

    /** quantity x rate. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal gstPercentage;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    @Builder.Default
    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal returnedQuantity = BigDecimal.ZERO;
}
