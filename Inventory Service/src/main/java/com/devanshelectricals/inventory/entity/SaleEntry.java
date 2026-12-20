package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.SalesChannel;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sales ledger: one row per product line sold, online or at the counter.
 * Append-only. A cancelled sale is never edited or deleted; instead a
 * reversal row with negative quantity and amounts is added on the day of
 * the cancellation, so every report is a plain SUM and past days never change.
 *
 * <p>Product details are snapshotted at the time of sale so reports stay
 * correct even if the product is later renamed or re-priced.
 */
@Entity
@Table(name = "sale_entries", indexes = {
        @Index(name = "idx_sale_date", columnList = "saleDate"),
        @Index(name = "idx_sale_year_month", columnList = "saleYear, saleMonth"),
        @Index(name = "idx_sale_variant", columnList = "variantId"),
        @Index(name = "idx_sale_product", columnList = "productId"),
        @Index(name = "idx_sale_order", columnList = "orderId"),
        @Index(name = "idx_sale_offline", columnList = "offlineSaleId")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SaleEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SalesChannel channel;

    /** Business date in the shop time zone (Asia/Kolkata). */
    @Column(nullable = false)
    private LocalDate saleDate;

    @Column(nullable = false)
    private int saleYear;

    /** 1 to 12. */
    @Column(nullable = false)
    private int saleMonth;

    @Column(nullable = false)
    private Long variantId;

    private Long productId;

    @Column(nullable = false, length = 80)
    private String sku;

    @Column(length = 200)
    private String productName;

    @Column(length = 120)
    private String brandName;

    @Column(length = 120)
    private String categoryName;

    @Column(length = 200)
    private String variantLabel;

    /** Negative on reversal rows. */
    @Column(nullable = false)
    private int quantity;

    /** Price per unit before GST. */
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal gstPercentage;

    /** quantity x unitPrice (before GST). */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    /** What the customer paid for this line: taxable + GST. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    /** Average purchase cost per unit at the time of sale; null if no purchase was ever recorded for this variant. */
    @Column(precision = 12, scale = 2)
    private BigDecimal unitCost;

    /** quantity x unitCost; null when unitCost is unknown. */
    @Column(precision = 14, scale = 2)
    private BigDecimal costAmount;

    /** Online sales: the order. */
    private Long orderId;

    /** Offline sales: the counter bill. */
    private Long offlineSaleId;

    /** HSN/SAC code at the time of sale, for the tax invoice. */
    @Column(length = 10)
    private String hsnCode;

    /** Reversal rows created by a partial return: the return (credit note). */
    private Long returnId;

    /** Reversal rows: the original sale row they (partly) cancel. */
    private Long reversesEntryId;

    /** True for rows that cancel out an earlier sale. */
    @Builder.Default
    @Column(nullable = false)
    private boolean reversal = false;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
