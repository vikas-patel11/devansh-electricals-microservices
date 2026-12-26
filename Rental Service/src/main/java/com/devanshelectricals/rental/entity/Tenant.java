package com.devanshelectricals.rental.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * A tenant (business or person). Tenants are not app users: reminders go to
 * the email/phone stored here, not through a User Service account.
 */
@Entity
@Table(name = "rental_tenants", indexes = @Index(name = "idx_tenant_phone", columnList = "phone"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Tenant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Business or person name as it should appear on rent invoices. */
    @Column(nullable = false, length = 160)
    private String name;

    @Column(length = 120)
    private String contactPerson;

    @Column(length = 20)
    private String phone;

    @Column(length = 20)
    private String alternatePhone;

    @Column(length = 160)
    private String email;

    @Column(length = 10)
    private String pan;

    @Column(length = 15)
    private String gstin;

    @Column(length = 300)
    private String address;

    @Column(length = 500)
    private String notes;

    @Builder.Default
    private boolean active = true;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
