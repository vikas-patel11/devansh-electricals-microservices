package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.Purchase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @EntityGraph(attributePaths = "lines")
    Optional<Purchase> findWithLinesById(Long id);

    /** pattern: lower-case LIKE on supplier / supplier invoice number ("%" for all). */
    @Query("""
            SELECT p FROM Purchase p
             WHERE p.purchaseDate BETWEEN :from AND :to
               AND (LOWER(p.supplierName) LIKE :pattern
                    OR LOWER(COALESCE(p.supplierInvoiceNumber, '')) LIKE :pattern)
            """)
    Page<Purchase> search(@Param("from") LocalDate from, @Param("to") LocalDate to,
                          @Param("pattern") String pattern, Pageable pageable);

    Page<Purchase> findBySupplierIdAndPurchaseDateBetween(Long supplierId, LocalDate from, LocalDate to, Pageable pageable);

    /** [purchaseDate, totalAmount, purchaseCount, units] */
    @Query("""
            SELECT p.purchaseDate, SUM(p.totalAmount), COUNT(p), SUM(p.itemCount)
              FROM Purchase p
             WHERE p.purchaseDate BETWEEN :from AND :to
             GROUP BY p.purchaseDate
            """)
    List<Object[]> daily(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Units bought per variant in a date range: [variantId, units, amount] */
    @Query("""
            SELECT l.variantId, SUM(l.quantity), SUM(l.lineTotal)
              FROM PurchaseLine l
             WHERE l.purchase.purchaseDate BETWEEN :from AND :to
             GROUP BY l.variantId
            """)
    List<Object[]> unitsByVariant(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
