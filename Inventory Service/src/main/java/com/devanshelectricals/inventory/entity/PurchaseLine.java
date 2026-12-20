package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "purchase_lines", indexes = @Index(name = "idx_purchase_line_variant", columnList = "variantId"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchaseLine {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_id", nullable = false)
    private Purchase purchase;

    @Column(nullable = false)
    private Long variantId;

    @Column(nullable = false, length = 80)
    private String sku;

    @Column(length = 200)
    private String productName;

    @Column(length = 200)
    private String variantLabel;

    @Column(nullable = false)
    private int quantity;

    /** Price paid per unit, before GST. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitCost;

    /** quantity x unitCost (before GST). */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal lineTotal;

    @Column(precision = 5, scale = 2)
    private BigDecimal gstPercentage;

    @Column(precision = 14, scale = 2)
    private BigDecimal gstAmount;
}
