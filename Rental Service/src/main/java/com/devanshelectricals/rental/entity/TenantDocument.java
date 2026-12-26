package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.DocumentType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A KYC/agreement document on record for a tenant. The file itself is kept
 * wherever the owner stores it (Drive, scanner folder); this tracks what was
 * collected, its number, expiry and whether it was verified.
 */
@Entity
@Table(name = "rental_tenant_documents", indexes = @Index(name = "idx_tenant_doc_tenant", columnList = "tenant_id"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "tenant_id", nullable = false)
    private Tenant tenant;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DocumentType type;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(length = 60)
    private String documentNumber;

    @Column(length = 500)
    private String link;

    private LocalDate expiryDate;

    private boolean verified;

    @Column(length = 500)
    private String notes;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
