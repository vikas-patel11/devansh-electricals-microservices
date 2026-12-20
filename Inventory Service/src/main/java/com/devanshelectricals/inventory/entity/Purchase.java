package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Goods bought from a supplier for the shop. Recording it adds the stock and updates each variant's average cost. */
@Entity
@Table(name = "purchases", indexes = @Index(name = "idx_purchase_date", columnList = "purchaseDate"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Purchase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 160)
    private String supplierName;

    /** The supplier's bill/invoice number. */
    @Column(length = 80)
    private String supplierInvoiceNumber;

    @Column(nullable = false)
    private LocalDate purchaseDate;

    @Column(nullable = false)
    private int itemCount;

    /** Sum of quantity x unit cost (before GST). */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    /** The supplier's account. Null only on purchases recorded before suppliers existed. */
    private Long supplierId;

    /** GST charged by the supplier on this bill. */
    @Column(precision = 14, scale = 2)
    private BigDecimal gstAmount;

    /** What the supplier bill comes to: totalAmount + gstAmount. */
    @Column(precision = 14, scale = 2)
    private BigDecimal grandTotal;

    /** False for a purchase recorded without GST. Null on older purchases. */
    private Boolean withGst;

    /** Paid to the supplier when the goods came; the rest is added to the supplier's balance. */
    @Column(precision = 14, scale = 2)
    private BigDecimal amountPaid;

    @Column(length = 255)
    private String note;

    private Long createdBy;

    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    @Builder.Default
    private List<PurchaseLine> lines = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
