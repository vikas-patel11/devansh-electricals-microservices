package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One row per product variant (SKU). {@code availableQuantity} is what can
 * still be sold; {@code reservedQuantity} is held against PENDING orders
 * that haven't been confirmed or released yet. Stock reservation/release/
 * confirmation always goes through {@code InventoryItemRepository}'s atomic
 * {@code @Modifying} queries — never a plain read-then-save — so concurrent
 * checkouts can never oversell the same variant.
 */
@Entity
@Table(name = "inventory_items")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long variantId;

    @Column(nullable = false)
    private Long productId;

    @Column(nullable = false, length = 80)
    private String sku;

    // ── Catalog snapshot, kept in sync from Product Service's catalog events.
    // Used for counter billing and sales reports; nullable for rows created
    // before these fields existed (a "Sync from catalog" fills them in).

    @Column(length = 200)
    private String productName;

    @Column(length = 120)
    private String brandName;

    @Column(length = 120)
    private String categoryName;

    /** Model descriptor, e.g. "1.5 sq mm · Red · coil". */
    @Column(length = 200)
    private String variantLabel;

    /** Current selling price per unit, before GST. */
    @Column(precision = 12, scale = 2)
    private BigDecimal sellingPrice;

    @Column(precision = 5, scale = 2)
    private BigDecimal gstPercentage;

    /** HSN code for GST invoices (e.g. 8544 for wires, 8414 for fans). Set by the shop owner. */
    @Column(length = 10)
    private String hsnCode;

    // ── Purchase cost, maintained by recorded purchases (before GST).

    /** Weighted-average cost per unit of the stock on hand. Null until the first purchase is recorded. */
    @Column(precision = 12, scale = 2)
    private BigDecimal averageCost;

    @Column(precision = 12, scale = 2)
    private BigDecimal lastPurchaseCost;

    @Builder.Default
    @Column(nullable = false)
    private int availableQuantity = 0;

    @Builder.Default
    @Column(nullable = false)
    private int reservedQuantity = 0;

    @Builder.Default
    @Column(nullable = false)
    private int lowStockThreshold = 10;

    /** Mirrors the variant's active/inactive status from Product Service — stock can still exist, but it stops being sellable. */
    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    /** Optimistic lock as a second line of defense; the real correctness guarantee is the atomic SQL in the repository. */
    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public int totalQuantity() {
        return availableQuantity + reservedQuantity;
    }

    public boolean isLowStock() {
        return availableQuantity <= lowStockThreshold;
    }
}
