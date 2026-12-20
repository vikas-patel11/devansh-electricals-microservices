package com.devanshelectricals.inventory.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Response shapes for counter bills, purchases, the sales ledger and the sales reports. */
public final class SalesDtos {

    private SalesDtos() {
    }

    // ─────────────────────────────────────────────────────────── ledger rows

    public record SaleLine(
            Long id,
            String channel,
            LocalDate saleDate,
            Long variantId,
            Long productId,
            String sku,
            String productName,
            String brandName,
            String categoryName,
            String variantLabel,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal gstPercentage,
            BigDecimal taxableAmount,
            BigDecimal gstAmount,
            BigDecimal totalAmount,
            Long orderId,
            Long offlineSaleId,
            boolean reversal,
            LocalDateTime createdAt,
            String hsnCode,
            Long returnId,
            Long reversesEntryId,
            /** Bill detail only: units of this (original) line that can still be returned. */
            Integer returnableQuantity
    ) {
    }

    public record SaleReturnView(
            Long id,
            String returnNumber,
            Long offlineSaleId,
            LocalDate returnDate,
            String refundMode,
            int itemCount,
            BigDecimal taxableAmount,
            BigDecimal gstAmount,
            BigDecimal totalAmount,
            String reason,
            LocalDateTime createdAt,
            List<SaleLine> lines
    ) {
    }

    public record OfflineSaleView(
            Long id,
            String billNumber,
            LocalDate saleDate,
            String customerName,
            String customerPhone,
            String paymentMode,
            int itemCount,
            BigDecimal taxableAmount,
            BigDecimal gstAmount,
            BigDecimal totalAmount,
            String status,
            String note,
            String voidReason,
            LocalDateTime voidedAt,
            LocalDateTime createdAt,
            /** Only filled on the detail endpoint. */
            List<SaleLine> lines,
            Long customerId,
            String customerGstin,
            String placeOfSupply,
            Boolean interState,
            BigDecimal amountPaid,
            BigDecimal returnedAmount,
            /** Detail endpoint only. */
            List<SaleReturnView> returns,
            /** False for a bill made without GST. */
            boolean withGst
    ) {
    }

    public record PurchaseLineView(
            Long variantId,
            String sku,
            String productName,
            String variantLabel,
            int quantity,
            BigDecimal unitCost,
            BigDecimal lineTotal,
            BigDecimal gstPercentage,
            BigDecimal gstAmount
    ) {
    }

    public record PurchaseView(
            Long id,
            String supplierName,
            String supplierInvoiceNumber,
            LocalDate purchaseDate,
            int itemCount,
            BigDecimal totalAmount,
            String note,
            LocalDateTime createdAt,
            /** Only filled on the detail endpoint. */
            List<PurchaseLineView> lines,
            Long supplierId,
            BigDecimal gstAmount,
            BigDecimal grandTotal,
            BigDecimal amountPaid,
            boolean withGst
    ) {
    }

    // ─────────────────────────────────────────────────────────── accounts

    public record PartyView(
            Long id,
            String type,
            String name,
            String phone,
            String email,
            String gstin,
            String address,
            String stateCode,
            BigDecimal creditLimit,
            BigDecimal balance,
            String note,
            boolean active,
            LocalDateTime createdAt
    ) {
    }

    public record AccountEntryView(
            Long id,
            String type,
            LocalDate entryDate,
            BigDecimal amount,
            BigDecimal balanceAfter,
            String paymentMode,
            String referenceType,
            Long referenceId,
            String referenceNumber,
            String note,
            LocalDateTime createdAt
    ) {
    }

    /** Money to collect from customers and to pay suppliers. */
    public record AccountsSummary(
            BigDecimal receivable,
            long customersWithDues,
            /** Advances customers have paid (shop owes them), as a positive number. */
            BigDecimal customerAdvances,
            BigDecimal payable,
            long suppliersWithDues,
            BigDecimal supplierAdvances
    ) {
    }

    // ─────────────────────────────────────────────────────────── reports

    /**
     * revenue = what customers paid (GST included). profit = taxable − cost,
     * counted only over sales whose purchase cost is known; costCoveragePct
     * says how much of the revenue that profit figure covers.
     */
    public record ChannelTotals(
            long units,
            BigDecimal revenue,
            BigDecimal taxable,
            BigDecimal gst,
            BigDecimal cost,
            BigDecimal profit,
            BigDecimal costCoveragePct,
            /** Online: orders. Offline: bills. Combined: both. */
            long tickets
    ) {
    }

    public record SalesSummary(
            LocalDate from,
            LocalDate to,
            ChannelTotals online,
            ChannelTotals offline,
            ChannelTotals combined,
            BigDecimal purchaseAmount,
            long purchaseCount,
            long purchasedUnits
    ) {
    }

    /** One day (daily report) or one month (monthly report). */
    public record PeriodRow(
            LocalDate date,
            Integer month,
            long onlineUnits,
            long offlineUnits,
            long units,
            BigDecimal onlineRevenue,
            BigDecimal offlineRevenue,
            BigDecimal revenue,
            BigDecimal profit,
            BigDecimal purchaseAmount
    ) {
    }

    /** One row of a ranking (by product, model, brand or category). */
    public record RankingRow(
            String key,
            String name,
            Long productId,
            Long variantId,
            String sku,
            String variantLabel,
            String brandName,
            long units,
            long onlineUnits,
            long offlineUnits,
            BigDecimal revenue,
            BigDecimal profit,
            BigDecimal marginPct,
            BigDecimal revenueSharePct,
            /** Model rankings only. */
            Long purchasedUnits,
            Integer availableQuantity,
            BigDecimal avgDailyUnits,
            BigDecimal daysOfCover
    ) {
    }

    public record MonthPoint(int month, long units, BigDecimal revenue, long onlineUnits, long offlineUnits) {
    }

    public record ModelPoint(Long variantId, String sku, String variantLabel, String brandName, long units, BigDecimal revenue) {
    }

    /** How one product sells month by month in a year, and which of its models sell most. */
    public record ProductTrend(
            Long productId,
            String productName,
            int year,
            List<MonthPoint> months,
            Integer bestMonth,
            Integer worstMonth,
            long totalUnits,
            BigDecimal totalRevenue,
            List<ModelPoint> models
    ) {
    }

    public record MonthTopProduct(Long productId, String productName, long units, BigDecimal revenue) {
    }

    public record MonthTop(int month, List<MonthTopProduct> products) {
    }

    public record StockInsight(
            Long variantId,
            Long productId,
            String sku,
            String productName,
            String variantLabel,
            String brandName,
            int availableQuantity,
            long unitsSold,
            BigDecimal avgDailyUnits,
            /** Days the current stock lasts at the recent selling rate; null when it isn't selling. */
            BigDecimal daysOfCover,
            LocalDate lastSoldOn,
            /** availableQuantity × average cost; null when cost is unknown. */
            BigDecimal stockValue,
            /** Units to buy to cover the target days at the recent rate (reorder list only). */
            Integer suggestedOrderQty
    ) {
    }

    public record StockInsights(
            int windowDays,
            int targetCoverDays,
            /** Selling, and will run out within the target cover days. */
            List<StockInsight> reorder,
            /** In stock but nothing sold within the window. */
            List<StockInsight> slowMovers,
            /** Stock value tied up in slow movers (only where cost is known). */
            BigDecimal slowMoverStockValue
    ) {
    }
}
