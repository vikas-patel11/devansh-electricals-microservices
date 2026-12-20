package com.devanshelectricals.inventory.entity;

import com.devanshelectricals.inventory.enums.PartyType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A shop customer with an account (udhaar / khata) or a supplier. Both have
 * the same shape and the same running-balance ledger ({@link AccountEntry});
 * {@code type} tells them apart.
 *
 * <p>{@code balance} is the sum of the party's ledger entries, maintained by
 * atomic increments whenever an entry is added. CUSTOMER: positive = the
 * customer owes the shop. SUPPLIER: positive = the shop owes the supplier.
 */
@Entity
@Table(name = "parties", indexes = {
        @Index(name = "idx_party_type_name", columnList = "type, name"),
        @Index(name = "idx_party_phone", columnList = "phone")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Party {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PartyType type;

    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 20)
    private String phone;

    @Column(length = 120)
    private String email;

    @Column(length = 15)
    private String gstin;

    @Column(length = 300)
    private String address;

    /** Two-digit GST state code (place of supply for customers). */
    @Column(length = 2)
    private String stateCode;

    /** Customers only: warn when a credit bill would take the balance above this. Null = no limit. */
    @Column(precision = 14, scale = 2)
    private BigDecimal creditLimit;

    @Builder.Default
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(length = 255)
    private String note;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    /** Removed by the shop. Kept (hidden) only when it has account history, so old bills and statements stay intact. */
    private Boolean deleted;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    private LocalDateTime updatedAt;
}
