package com.devanshelectricals.inventory.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * The shop's own details printed on GST tax invoices and credit notes.
 * A single row (id = 1).
 */
@Entity
@Table(name = "shop_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopSettings {

    public static final long SINGLETON_ID = 1L;

    @Id
    private Long id;

    @Column(length = 160)
    private String legalName;

    @Column(length = 160)
    private String tradeName;

    @Column(length = 15)
    private String gstin;

    @Column(length = 200)
    private String addressLine1;

    @Column(length = 200)
    private String addressLine2;

    @Column(length = 80)
    private String city;

    @Column(length = 80)
    private String state;

    /** Two-digit GST state code, e.g. "27" for Maharashtra. Decides CGST+SGST vs IGST. */
    @Column(length = 2)
    private String stateCode;

    @Column(length = 10)
    private String pincode;

    @Column(length = 20)
    private String phone;

    @Column(length = 120)
    private String email;

    /** Invoice number prefix, e.g. "INV" gives INV/26-27/00001. */
    @Column(length = 10)
    private String invoicePrefix;

    /** Prefix for bills made without GST, e.g. "BILL" gives BILL/26-27/00001 (kept apart from tax invoices). */
    @Column(length = 10)
    private String nonGstPrefix;

    /** Credit note (return) prefix, e.g. "CN". */
    @Column(length = 10)
    private String creditNotePrefix;

    @Column(length = 120)
    private String bankName;

    @Column(length = 40)
    private String bankAccountNumber;

    @Column(length = 20)
    private String bankIfsc;

    @Column(length = 60)
    private String upiId;

    /** Footer text: terms, return policy, thank-you line. */
    @Column(length = 1000)
    private String invoiceTerms;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
