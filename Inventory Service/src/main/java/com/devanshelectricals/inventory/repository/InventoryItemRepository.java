package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.InventoryItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryItemRepository extends JpaRepository<InventoryItem, Long> {

    Optional<InventoryItem> findByVariantId(Long variantId);

    /** Row-locked read for read-modify-write updates (purchase: quantity + average cost together). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM InventoryItem i WHERE i.variantId = :variantId")
    Optional<InventoryItem> findForUpdate(@Param("variantId") Long variantId);

    List<InventoryItem> findByVariantIdIn(List<Long> variantIds);

    Optional<InventoryItem> findFirstByProductIdAndProductNameIsNotNull(Long productId);

    boolean existsByVariantId(Long variantId);

    /** Compares two columns of the same row (availableQuantity vs. its own lowStockThreshold) — not expressible via method-name derivation. */
    @Query("SELECT i FROM InventoryItem i WHERE i.active = true AND i.availableQuantity <= i.lowStockThreshold")
    List<InventoryItem> findLowStockItems();

    /**
     * Admin stock list. {@code pattern} searches catalog text and SKU; the other
     * patterns constrain the catalog snapshot. {@code raw} also matches an exact variant id. {@code filter} is one of
     * ALL, IN_STOCK, LOW, OUT, INACTIVE.
     */
    @Query(value = """
            SELECT i FROM InventoryItem i
             WHERE (LOWER(i.sku) LIKE :pattern
                    OR LOWER(COALESCE(i.productName, '')) LIKE :pattern
                    OR LOWER(COALESCE(i.brandName, '')) LIKE :pattern
                    OR LOWER(COALESCE(i.categoryName, '')) LIKE :pattern
                    OR LOWER(COALESCE(i.variantLabel, '')) LIKE :pattern
                    OR CAST(i.variantId AS String) = :raw)
               AND LOWER(COALESCE(i.categoryName, '')) LIKE :categoryPattern
               AND LOWER(COALESCE(i.brandName, '')) LIKE :brandPattern
               AND LOWER(COALESCE(i.productName, '')) LIKE :productPattern
               AND (:variantId IS NULL OR i.variantId = :variantId)
               AND (:filter = 'ALL'
                    OR (:filter = 'IN_STOCK' AND i.active = true AND i.availableQuantity > i.lowStockThreshold)
                    OR (:filter = 'LOW'      AND i.active = true AND i.availableQuantity > 0 AND i.availableQuantity <= i.lowStockThreshold)
                    OR (:filter = 'OUT'      AND i.active = true AND i.availableQuantity <= 0)
                    OR (:filter = 'INACTIVE' AND i.active = false))
            """)
    Page<InventoryItem> search(@Param("pattern") String pattern, @Param("raw") String raw,
                               @Param("categoryPattern") String categoryPattern,
                               @Param("brandPattern") String brandPattern,
                               @Param("productPattern") String productPattern,
                               @Param("variantId") Long variantId,
                               @Param("filter") String filter, Pageable pageable);

    /** One row: total, inactive, out-of-stock, low-stock, units available, units reserved. */
    @Query("""
            SELECT COUNT(i),
                   SUM(CASE WHEN i.active = false THEN 1 ELSE 0 END),
                   SUM(CASE WHEN i.active = true AND i.availableQuantity <= 0 THEN 1 ELSE 0 END),
                   SUM(CASE WHEN i.active = true AND i.availableQuantity > 0 AND i.availableQuantity <= i.lowStockThreshold THEN 1 ELSE 0 END),
                   SUM(i.availableQuantity),
                   SUM(i.reservedQuantity)
              FROM InventoryItem i
            """)
    List<Object[]> summaryRow();

    /**
     * Moves {@code qty} from available to reserved, but ONLY if enough is
     * available right now — the WHERE clause and the UPDATE run as one atomic
     * statement in the database, so two concurrent checkouts for the last unit
     * of a variant can never both succeed. The caller checks the returned row
     * count: 1 means the reservation happened, 0 means there wasn't enough stock.
     */
    // clearAutomatically: a bulk UPDATE query bypasses the persistence context, so
    // without this, an InventoryItem loaded earlier in the same transaction (e.g.
    // by a prior find()) would still look stale to later reads in that same
    // transaction. flushAutomatically ensures any pending (non-bulk) changes are
    // written first, so this UPDATE's WHERE clause sees them.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItem i
               SET i.availableQuantity = i.availableQuantity - :qty,
                   i.reservedQuantity  = i.reservedQuantity + :qty
             WHERE i.variantId = :variantId
               AND i.availableQuantity >= :qty
            """)
    int reserve(@Param("variantId") Long variantId, @Param("qty") int qty);

    /** Compensating action: moves {@code qty} back from reserved to available. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItem i
               SET i.reservedQuantity  = i.reservedQuantity - :qty,
                   i.availableQuantity = i.availableQuantity + :qty
             WHERE i.variantId = :variantId
               AND i.reservedQuantity >= :qty
            """)
    int release(@Param("variantId") Long variantId, @Param("qty") int qty);

    /** Order confirmed and paid: the reserved stock is permanently gone — deduct it instead of returning it to available. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItem i
               SET i.reservedQuantity = i.reservedQuantity - :qty
             WHERE i.variantId = :variantId
               AND i.reservedQuantity >= :qty
            """)
    int confirmDeduction(@Param("variantId") Long variantId, @Param("qty") int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE InventoryItem i SET i.availableQuantity = i.availableQuantity + :qty WHERE i.variantId = :variantId")
    int addStock(@Param("variantId") Long variantId, int qty);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE InventoryItem i
               SET i.availableQuantity = i.availableQuantity - :qty
             WHERE i.variantId = :variantId
               AND i.availableQuantity >= :qty
            """)
    int removeStock(@Param("variantId") Long variantId, @Param("qty") int qty);
}
