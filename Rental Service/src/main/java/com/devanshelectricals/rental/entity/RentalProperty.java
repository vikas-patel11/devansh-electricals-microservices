package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.PropertyCategory;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** A building or complex the owner rents out space in, e.g. "Market Road gala complex". */
@Entity
@Table(name = "rental_properties")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RentalProperty {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private PropertyCategory category = PropertyCategory.COMMERCIAL;

    private String addressLine1;
    private String addressLine2;

    @Column(length = 120)
    private String city;

    @Column(length = 80)
    private String state;

    @Column(length = 10)
    private String pincode;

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
