package com.devanshelectricals.product.entity;

import com.devanshelectricals.product.enums.ProductStatus;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "product_variants")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@EntityListeners(AuditingEntityListener.class)
public class ProductVariant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brand_id", nullable = false)
    private Brand brand;

    @Column(unique = true, nullable = false, length = 80)
    private String sku;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    /** Nullable — no discount active when absent. Always &lt;= price; enforced in the service layer. */
    @Column(precision = 10, scale = 2)
    private BigDecimal discountPrice;

    // @ColumnDefault: added to an EXISTING product_variants table by ddl-auto=update;
    // existing rows get 18% (the standard GST slab for most electrical goods).
    @Builder.Default
    @org.hibernate.annotations.ColumnDefault("18.00")
    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal gstPercentage = new BigDecimal("18.00");

    @Column(length = 1000)
    private String specifications;

    private String unit;

    /** Free-text size descriptor where applicable (e.g. "1.5 sq mm", "9W", "32mm"). */
    private String size;

    /** Free-text colour where applicable (e.g. switches, fittings). Null for products with no colour variation. */
    private String color;

    /** Kilograms, used for shipping weight calculations. Nullable where not tracked. */
    @Column(precision = 8, scale = 3)
    private BigDecimal weight;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    private ProductStatus status = ProductStatus.ACTIVE;

    @CreatedDate
    @Column(updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    private LocalDateTime updatedAt;
}
