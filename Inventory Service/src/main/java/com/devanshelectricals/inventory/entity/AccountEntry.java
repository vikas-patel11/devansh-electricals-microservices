package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.AccountEntryType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Append-only account statement line for a customer or supplier. See {@link Party} for the sign convention. */
@Entity
@Table(name = "account_entries", indexes = @Index(name = "idx_account_party_date", columnList = "partyId, entryDate"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long partyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AccountEntryType type;

    @Column(nullable = false)
    private LocalDate entryDate;

    /** Signed: + increases the balance, − decreases it. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal amount;

    /** Balance right after this entry, for the statement view. */
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal balanceAfter;

    /** Payment entries: how the money moved (CASH, UPI, ...). */
    @Column(length = 20)
    private String paymentMode;

    /** e.g. BILL, PURCHASE, RETURN. */
    @Column(length = 20)
    private String referenceType;

    private Long referenceId;

    /** Human reference, e.g. the invoice or credit-note number. */
    @Column(length = 60)
    private String referenceNumber;

    @Column(length = 255)
    private String note;

    private Long createdBy;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
