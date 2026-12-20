package com.devanshelectricals.product.repository;

import com.devanshelectricals.product.entity.ProductVariant;
import com.devanshelectricals.product.enums.ProductStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProductVariantRepository extends JpaRepository<ProductVariant, Long> {

    Optional<ProductVariant> findBySku(String sku);

    List<ProductVariant> findByProductIdAndStatus(Long productId, ProductStatus status);

    /** Batch fetch for search-result pages — avoids one query per product (N+1); brand is fetched with it for the card. */
    @EntityGraph(attributePaths = "brand")
    List<ProductVariant> findByProductIdInAndStatus(List<Long> productIds, ProductStatus status);

    /** Per category and brand: how many active products sell under that brand. [categoryId, brandId, brandName, logoUrl, products] */
    @Query("""
            SELECT p.category.id, b.id, b.name, b.logoUrl, COUNT(DISTINCT p.id)
              FROM ProductVariant v JOIN v.product p JOIN v.brand b
             WHERE p.active = true AND v.status = :status AND b.active = true
             GROUP BY p.category.id, b.id, b.name, b.logoUrl
            """)
    List<Object[]> categoryBrandCounts(@Param("status") ProductStatus status);
}
