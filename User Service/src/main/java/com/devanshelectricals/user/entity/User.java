package com.devanshelectricals.user.entity;

import com.devanshelectricals.common.enums.UserRole;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/**
 * NOTE: uses @Getter/@Setter rather than Lombok's @Data on purpose — @Data's
 * generated equals()/hashCode()/toString() over every field is unsafe on a JPA
 * entity (same reasoning as Product/ProductVariant in Product Service).
 */
@Entity
@Table(name = "users")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String firstName;

    private String lastName;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(unique = true, nullable = false)
    private String mobile;

    private String password;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private UserRole role = UserRole.CUSTOMER;

    // false until email is verified
    @Builder.Default
    private boolean enabled = false;

    // email verification token (UUID stored here)
    private String emailVerificationToken;

    private LocalDateTime emailVerificationTokenExpiry;

    @Builder.Default
    private boolean emailVerified = false;

    /**
     * Administrative lock, independent of email verification — set by an admin
     * via the account activation/deactivation endpoint. A disabled account is
     * rejected at login and at every subsequent JWT check, even with a
     * still-valid token, because User Service's filter reloads the user from
     * the database rather than trusting the token's claims alone.
     */
    // @ColumnDefault: ddl-auto=update adds this column to an EXISTING users table;
    // a NOT NULL column without a DB default would fail that ALTER on any table with rows.
    @Builder.Default
    @ColumnDefault("false")
    @Column(nullable = false)
    private boolean accountDisabled = false;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
