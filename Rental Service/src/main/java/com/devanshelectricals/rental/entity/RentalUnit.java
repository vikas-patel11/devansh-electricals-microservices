package com.devanshelectricals.rental.entity;

import com.devanshelectricals.rental.enums.UnitStatus;
import com.devanshelectricals.rental.enums.UnitType;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** One rentable space (gala, shop, office...) inside a property. */
@Entity
@Table(name = "rental_units", uniqueConstraints = @UniqueConstraint(name = "uk_unit_number_per_property",
        columnNames = {"property_id", "unit_number"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RentalUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "property_id", nullable = false)
    private RentalProperty property;

    @Column(name = "unit_number", nullable = false, length = 60)
    private String unitNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private UnitType unitType = UnitType.SHOP;

    @Column(length = 60)
    private String floor;

    @Column(precision = 10, scale = 2)
    private BigDecimal areaSqFt;

    /** Asking rent while vacant; the lease carries the actual agreed rent. */
    @Column(precision = 12, scale = 2)
    private BigDecimal expectedRent;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private UnitStatus status = UnitStatus.VACANT;

    @Column(length = 500)
    private String notes;

    @ElementCollection
    @CollectionTable(name = "rental_unit_electricity_history", joinColumns = @JoinColumn(name = "unit_id"))
    @OrderColumn(name = "entry_order")
    @Builder.Default
    private List<ElectricityHistoryEntry> electricityHistory = new ArrayList<>();

    @Builder.Default
    @Column(nullable = false)
    @ColumnDefault("0")
    private long electricityHistoryRevision = 0;

    @Builder.Default
    private boolean active = true;

    @Version
    @Column(nullable = false)
    @ColumnDefault("0")
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
