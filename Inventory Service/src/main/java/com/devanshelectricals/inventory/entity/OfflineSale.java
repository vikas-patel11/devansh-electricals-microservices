package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.OfflineSaleStatus;
import com.devanshelectricals.inventory.enums.PaymentMode;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** A shop-counter bill. Its lines live in {@link SaleEntry} (offlineSaleId = this id). */
@Entity
@Table(name = "offline_sales", indexes = @Index(name = "idx_offline_sale_date", columnList = "saleDate"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OfflineSale {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** e.g. POS-20261202-7. Set right after the first save (needs the id). */
    @Column(unique = true, length = 40)
    private String billNumber;

    @Column(nullable = false)
    private LocalDate saleDate;

    @Column(length = 120)
    private String customerName;

    @Column(length = 20)
    private String customerPhone;

    /** The customer's account (udhaar/khata), if the bill is on one. Required for CREDIT bills. */
    private Long customerId;

    /** Buyer's GSTIN for a B2B tax invoice. */
    @Column(length = 15)
    private String customerGstin;

    /** Two-digit GST state code of the place of supply. */
    @Column(length = 2)
    private String placeOfSupply;

    /** True when place of supply differs from the shop's state: IGST instead of CGST + SGST. */
    private Boolean interState;

    /** False for a bill made without GST. Null on bills from before the option existed (those had GST). */
    private Boolean withGst;

    /** Paid at the counter when the bill was made. Equals the total except for CREDIT bills. */
    @Column(precision = 14, scale = 2)
    private BigDecimal amountPaid;

    /** Value of items returned so far (incl. GST). */
    @Column(precision = 14, scale = 2)
    private BigDecimal returnedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMode paymentMode;

    @Column(nullable = false)
    private int itemCount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private OfflineSaleStatus status = OfflineSaleStatus.COMPLETED;

    @Column(length = 255)
    private String note;

    @Column(length = 255)
    private String voidReason;

    private LocalDateTime voidedAt;

    /** Staff user id (from the JWT) who made the bill. */
    private Long createdBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
