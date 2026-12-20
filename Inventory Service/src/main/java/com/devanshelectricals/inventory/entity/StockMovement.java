package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.StockMovementType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** Append-only audit trail — every quantity change on an InventoryItem gets one row here. Never updated, never deleted. */
@Entity
@Table(name = "stock_movements")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockMovement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long variantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private StockMovementType type;

    @Column(nullable = false)
    private int quantity;

    /** Order id for RESERVED/RESERVATION_RELEASED/RESERVATION_CONFIRMED movements; null for admin stock-in/adjustment. */
    private Long referenceOrderId;

    @Column(length = 255)
    private String note;

    /**
     * For RESERVED movements from online orders: the effective unit price
     * (before GST) and GST rate the customer was charged, so the sale can be
     * recorded with the right amount when the order is confirmed.
     */
    @Column(precision = 12, scale = 2)
    private java.math.BigDecimal unitPrice;

    @Column(precision = 5, scale = 2)
    private java.math.BigDecimal gstPercentage;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
