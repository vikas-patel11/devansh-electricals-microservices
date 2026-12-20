package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.ChallanEnums;
import com.devanshelectricals.inventory.enums.PartyType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A delivery challan: a document that travels with goods moved without (or
 * before) a tax invoice — supply billed later, sale on approval, repair, job
 * work, stock transfer, demo, sample, return to supplier. Can also record a
 * challan received from a supplier (INWARD).
 *
 * <p>Party details are copied onto the challan so the printed document never
 * changes if the customer/supplier account is edited later.
 */
@Entity
@Table(name = "challans", indexes = {
        @Index(name = "idx_challan_date", columnList = "challanDate"),
        @Index(name = "idx_challan_party", columnList = "partyId")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Challan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** e.g. DC/26-27/00001 (outward) or RC/26-27/00001 (inward). */
    @Column(unique = true, length = 40)
    private String challanNumber;

    @Column(nullable = false)
    private LocalDate challanDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ChallanEnums.Direction direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ChallanEnums.Purpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ChallanEnums.Status status = ChallanEnums.Status.ISSUED;

    // ── party (snapshot; partyId links to a customer/supplier account when chosen)

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private PartyType partyType;

    private Long partyId;

    @Column(nullable = false, length = 160)
    private String partyName;

    @Column(length = 300)
    private String partyAddress;

    @Column(length = 20)
    private String partyPhone;

    @Column(length = 15)
    private String partyGstin;

    @Column(length = 2)
    private String partyStateCode;

    // ── transport & references

    /** Other side's document number, e.g. the supplier's challan no. on an inward challan, or a PO number. */
    @Column(length = 60)
    private String referenceNumber;

    @Column(length = 20)
    private String vehicleNumber;

    @Column(length = 120)
    private String transporterName;

    @Column(length = 20)
    private String ewayBillNumber;

    // ── options

    /** Goods are expected back (repair, approval, demo...). */
    @Column(nullable = false)
    private boolean returnable;

    private LocalDate expectedReturnDate;

    /** Stocked items move stock: outward takes off the shelf, inward adds. */
    @Column(nullable = false)
    private boolean affectsStock;

    /** Print rate and amount columns. */
    @Column(nullable = false)
    private boolean showRates;

    /** Charge/show GST on the challan. */
    @Column(nullable = false)
    private boolean withGst;

    // ── totals

    @Column(nullable = false, precision = 14, scale = 3)
    private BigDecimal totalQuantity;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal taxableAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal gstAmount;

    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(length = 500)
    private String notes;

    @Column(length = 255)
    private String cancelReason;

    /** Set when converted into a bill. */
    private Long offlineSaleId;

    @Column(length = 40)
    private String billNumber;

    private Long createdBy;

    @OneToMany(mappedBy = "challan", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id ASC")
    @Builder.Default
    private List<ChallanLine> lines = new ArrayList<>();

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
