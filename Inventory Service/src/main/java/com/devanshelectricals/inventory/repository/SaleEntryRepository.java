package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.SaleEntry;
import com.devanshelectricals.inventory.enums.SalesChannel;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Aggregations for the sales reports. Every amount query returns, per group:
 * units, taxable (before GST), GST, total (paid by customer), cost (only rows
 * whose cost is known), and the taxable amount of those same costed rows —
 * profit is computed from the last two so unknown costs never inflate it.
 */
@Repository
public interface SaleEntryRepository extends JpaRepository<SaleEntry, Long> {

    List<SaleEntry> findByOfflineSaleIdAndReversalFalse(Long offlineSaleId);

    List<SaleEntry> findByOfflineSaleIdOrderByIdAsc(Long offlineSaleId);

    List<SaleEntry> findByReturnIdOrderByIdAsc(Long returnId);

    /** Units already reversed (returned or cancelled) per original line of a bill: [originalEntryId, units] */
    @Query("""
            SELECT s.reversesEntryId, SUM(-s.quantity)
              FROM SaleEntry s
             WHERE s.offlineSaleId = :saleId AND s.reversal = true AND s.reversesEntryId IS NOT NULL
             GROUP BY s.reversesEntryId
            """)
    List<Object[]> reversedUnitsByLine(@Param("saleId") Long saleId);

    boolean existsByOrderIdAndReversal(Long orderId, boolean reversal);

    List<SaleEntry> findByOrderIdAndReversalFalse(Long orderId);

    /** Ledger listing with optional text search on SKU / product / brand (pattern is lower-case LIKE, "%" for all). */
    @Query("""
            SELECT s FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to
               AND s.channel IN :channels
               AND (LOWER(s.sku) LIKE :pattern
                    OR LOWER(COALESCE(s.productName, '')) LIKE :pattern
                    OR LOWER(COALESCE(s.brandName, '')) LIKE :pattern)
            """)
    Page<SaleEntry> ledger(@Param("from") LocalDate from, @Param("to") LocalDate to,
                           @Param("channels") Collection<SalesChannel> channels,
                           @Param("pattern") String pattern, Pageable pageable);

    // ─────────────────────────────────────────────── totals

    /**
     * [channel, units, taxable, gst, total, cost, costedTaxable, orderCount, billCount, cancelledOrders, cancelledBills]
     * — a cancellation reverses the whole remaining order/bill (rows without a returnId), so
     * net tickets = count − cancelled. Partial returns (rows with a returnId) don't cancel a ticket.
     */
    @Query("""
            SELECT s.channel, SUM(s.quantity), SUM(s.taxableAmount), SUM(s.gstAmount), SUM(s.totalAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END),
                   COUNT(DISTINCT CASE WHEN s.reversal = false THEN s.orderId END),
                   COUNT(DISTINCT CASE WHEN s.reversal = false THEN s.offlineSaleId END),
                   COUNT(DISTINCT CASE WHEN s.reversal = true AND s.returnId IS NULL THEN s.orderId END),
                   COUNT(DISTINCT CASE WHEN s.reversal = true AND s.returnId IS NULL THEN s.offlineSaleId END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to
             GROUP BY s.channel
            """)
    List<Object[]> totalsByChannel(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** [saleDate, channel, units, total, taxable, cost, costedTaxable] */
    @Query("""
            SELECT s.saleDate, s.channel, SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to
             GROUP BY s.saleDate, s.channel
            """)
    List<Object[]> daily(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** [saleMonth, channel, units, total, taxable, cost, costedTaxable] */
    @Query("""
            SELECT s.saleMonth, s.channel, SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleYear = :year
             GROUP BY s.saleMonth, s.channel
            """)
    List<Object[]> monthly(@Param("year") int year);

    // ─────────────────────────────────────────────── by product / model / brand / category
    // Common tail: units, total, taxable, cost, costedTaxable, onlineUnits, offlineUnits

    /** [productId, productName, ...tail] */
    @Query("""
            SELECT s.productId, MAX(s.productName),
                   SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.ONLINE THEN s.quantity ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.OFFLINE THEN s.quantity ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to AND s.channel IN :channels
             GROUP BY s.productId
            """)
    List<Object[]> byProduct(@Param("from") LocalDate from, @Param("to") LocalDate to,
                             @Param("channels") Collection<SalesChannel> channels);

    /** [variantId, sku, productName, variantLabel, brandName, productId, ...tail] */
    @Query("""
            SELECT s.variantId, MAX(s.sku), MAX(s.productName), MAX(s.variantLabel), MAX(s.brandName), MAX(s.productId),
                   SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.ONLINE THEN s.quantity ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.OFFLINE THEN s.quantity ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to AND s.channel IN :channels
             GROUP BY s.variantId
            """)
    List<Object[]> byVariant(@Param("from") LocalDate from, @Param("to") LocalDate to,
                             @Param("channels") Collection<SalesChannel> channels);

    /** [brandName, ...tail] */
    @Query("""
            SELECT COALESCE(s.brandName, ''),
                   SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.ONLINE THEN s.quantity ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.OFFLINE THEN s.quantity ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to AND s.channel IN :channels
             GROUP BY COALESCE(s.brandName, '')
            """)
    List<Object[]> byBrand(@Param("from") LocalDate from, @Param("to") LocalDate to,
                           @Param("channels") Collection<SalesChannel> channels);

    /** [categoryName, ...tail] */
    @Query("""
            SELECT COALESCE(s.categoryName, ''),
                   SUM(s.quantity), SUM(s.totalAmount), SUM(s.taxableAmount),
                   SUM(COALESCE(s.costAmount, 0)),
                   SUM(CASE WHEN s.costAmount IS NOT NULL THEN s.taxableAmount ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.ONLINE THEN s.quantity ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.OFFLINE THEN s.quantity ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleDate BETWEEN :from AND :to AND s.channel IN :channels
             GROUP BY COALESCE(s.categoryName, '')
            """)
    List<Object[]> byCategory(@Param("from") LocalDate from, @Param("to") LocalDate to,
                              @Param("channels") Collection<SalesChannel> channels);

    // ─────────────────────────────────────────────── trends

    /** One product, month by month: [saleMonth, units, total, onlineUnits, offlineUnits] */
    @Query("""
            SELECT s.saleMonth, SUM(s.quantity), SUM(s.totalAmount),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.ONLINE THEN s.quantity ELSE 0 END),
                   SUM(CASE WHEN s.channel = com.devanshelectricals.inventory.enums.SalesChannel.OFFLINE THEN s.quantity ELSE 0 END)
              FROM SaleEntry s
             WHERE s.saleYear = :year AND s.productId = :productId
             GROUP BY s.saleMonth
            """)
    List<Object[]> productMonthly(@Param("year") int year, @Param("productId") Long productId);

    /** One product's models (variants) over a date range: [variantId, sku, variantLabel, brandName, units, total] */
    @Query("""
            SELECT s.variantId, MAX(s.sku), MAX(s.variantLabel), MAX(s.brandName), SUM(s.quantity), SUM(s.totalAmount)
              FROM SaleEntry s
             WHERE s.productId = :productId AND s.saleDate BETWEEN :from AND :to
             GROUP BY s.variantId
            """)
    List<Object[]> productVariants(@Param("productId") Long productId,
                                   @Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Every product, month by month, for a year: [saleMonth, productId, productName, units, total] */
    @Query("""
            SELECT s.saleMonth, s.productId, MAX(s.productName), SUM(s.quantity), SUM(s.totalAmount)
              FROM SaleEntry s
             WHERE s.saleYear = :year
             GROUP BY s.saleMonth, s.productId
            """)
    List<Object[]> monthlyByProduct(@Param("year") int year);

    // ─────────────────────────────────────────────── stock insights

    /** Units sold per variant since a date: [variantId, units] */
    @Query("""
            SELECT s.variantId, SUM(s.quantity)
              FROM SaleEntry s
             WHERE s.saleDate >= :since
             GROUP BY s.variantId
            """)
    List<Object[]> unitsSoldSince(@Param("since") LocalDate since);

    /** Net units sold per product since a date: [productId, categoryName, units] */
    @Query("""
            SELECT s.productId, MAX(s.categoryName), SUM(s.quantity)
              FROM SaleEntry s
             WHERE s.saleDate >= :since AND s.productId IS NOT NULL
             GROUP BY s.productId
            """)
    List<Object[]> unitsByProductSince(@Param("since") LocalDate since);

    /** Last day each variant sold (ignoring reversals): [variantId, lastSaleDate] */
    @Query("""
            SELECT s.variantId, MAX(s.saleDate)
              FROM SaleEntry s
             WHERE s.reversal = false
             GROUP BY s.variantId
            """)
    List<Object[]> lastSaleDates();
}
