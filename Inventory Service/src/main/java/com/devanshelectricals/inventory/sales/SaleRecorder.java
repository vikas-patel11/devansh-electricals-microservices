package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.inventory.entity.InventoryItem;
import com.devanshelectricals.inventory.entity.SaleEntry;
import com.devanshelectricals.inventory.entity.StockMovement;
import com.devanshelectricals.inventory.enums.SalesChannel;
import com.devanshelectricals.inventory.repository.InventoryItemRepository;
import com.devanshelectricals.inventory.repository.SaleEntryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static com.devanshelectricals.inventory.sales.BusinessClock.money;
import static com.devanshelectricals.inventory.sales.BusinessClock.orZero;

/**
 * Writes the sales ledger ({@link SaleEntry}). Always called inside the same
 * transaction that moves the stock, so the ledger and stock levels can never
 * disagree. Every method is idempotent.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SaleRecorder {

    private final SaleEntryRepository sales;
    private final InventoryItemRepository items;

    /** An online order was paid and confirmed: one ledger row per reserved line, at the price the customer paid. */
    public void recordOnline(Long orderId, List<StockMovement> reservedLines) {
        if (sales.existsByOrderIdAndReversal(orderId, false)) {
            return; // already recorded (event redelivery)
        }
        LocalDate today = BusinessClock.today();
        for (StockMovement m : reservedLines) {
            InventoryItem item = items.findByVariantId(m.getVariantId()).orElse(null);
            BigDecimal unitPrice = m.getUnitPrice() != null ? m.getUnitPrice()
                    : item != null ? orZero(item.getSellingPrice()) : BigDecimal.ZERO;
            BigDecimal gstPct = m.getGstPercentage() != null ? m.getGstPercentage()
                    : item != null ? orZero(item.getGstPercentage()) : BigDecimal.ZERO;

            BigDecimal taxable = money(unitPrice.multiply(BigDecimal.valueOf(m.getQuantity())));
            BigDecimal gst = money(taxable.multiply(gstPct).divide(BusinessClock.HUNDRED, 4, java.math.RoundingMode.HALF_UP));
            sales.save(entry(SalesChannel.ONLINE, today, item, m.getVariantId(), m.getQuantity(),
                    money(unitPrice), gstPct, taxable, gst, orderId, null));
        }
        log.info("Online sale recorded for orderId={}: {} line(s)", orderId, reservedLines.size());
    }

    /** A confirmed online order was cancelled before dispatch: reverse its ledger rows (dated today). */
    public void reverseOnline(Long orderId) {
        if (sales.existsByOrderIdAndReversal(orderId, true)) {
            return;
        }
        List<SaleEntry> originals = sales.findByOrderIdAndReversalFalse(orderId);
        originals.forEach(o -> reversePartial(o, o.getQuantity(), null));
        if (!originals.isEmpty()) {
            log.info("Online sale reversed for orderId={}: {} line(s)", orderId, originals.size());
        }
    }

    /**
     * One counter-bill line. {@code pricePerUnitInclGst} is what the shop
     * charged per unit, GST included (as shops normally quote); the before-GST
     * split is derived from the variant's GST rate.
     */
    public SaleEntry recordOffline(Long offlineSaleId, LocalDate saleDate, InventoryItem item, int quantity,
                                   BigDecimal pricePerUnitInclGst, BigDecimal gstPct) {
        BigDecimal total = money(pricePerUnitInclGst.multiply(BigDecimal.valueOf(quantity)));
        BigDecimal taxable = money(total.multiply(BusinessClock.HUNDRED)
                .divide(BusinessClock.HUNDRED.add(gstPct), 4, java.math.RoundingMode.HALF_UP));
        BigDecimal gst = total.subtract(taxable);
        BigDecimal unitPrice = money(taxable.divide(BigDecimal.valueOf(quantity), 4, java.math.RoundingMode.HALF_UP));
        return sales.save(entry(SalesChannel.OFFLINE, saleDate, item, item.getVariantId(), quantity,
                unitPrice, gstPct, taxable, gst, null, offlineSaleId));
    }

    /**
     * A counter bill was voided: reverse whatever is still sold on it (lines
     * already partly returned only have their remaining units reversed).
     * Returns the reversal rows; each row's -quantity is the units put back.
     */
    public List<SaleEntry> reverseOffline(Long offlineSaleId) {
        java.util.Map<Long, Long> reversed = new java.util.HashMap<>();
        for (Object[] r : sales.reversedUnitsByLine(offlineSaleId)) {
            reversed.put((Long) r[0], ((Number) r[1]).longValue());
        }
        List<SaleEntry> out = new java.util.ArrayList<>();
        for (SaleEntry o : sales.findByOfflineSaleIdAndReversalFalse(offlineSaleId)) {
            int remaining = o.getQuantity() - reversed.getOrDefault(o.getId(), 0L).intValue();
            if (remaining > 0) {
                out.add(reversePartial(o, remaining, null));
            }
        }
        return out;
    }

    /**
     * Reverses {@code qty} units of one original sale line (a return, or a
     * cancellation), dated today. Amounts are the original per-unit amounts
     * times qty, so a full reversal nets the line to exactly zero.
     */
    public SaleEntry reversePartial(SaleEntry o, int qty, Long returnId) {
        LocalDate today = BusinessClock.today();
        BigDecimal total;
        BigDecimal taxable;
        if (qty == o.getQuantity()) {
            total = o.getTotalAmount();
            taxable = o.getTaxableAmount();
        } else {
            BigDecimal q = BigDecimal.valueOf(qty);
            BigDecimal n = BigDecimal.valueOf(o.getQuantity());
            total = money(o.getTotalAmount().multiply(q).divide(n, 4, java.math.RoundingMode.HALF_UP));
            taxable = money(o.getTaxableAmount().multiply(q).divide(n, 4, java.math.RoundingMode.HALF_UP));
        }
        BigDecimal gst = total.subtract(taxable);
        return sales.save(SaleEntry.builder()
                .channel(o.getChannel())
                .saleDate(today)
                .saleYear(today.getYear())
                .saleMonth(today.getMonthValue())
                .variantId(o.getVariantId())
                .productId(o.getProductId())
                .sku(o.getSku())
                .productName(o.getProductName())
                .brandName(o.getBrandName())
                .categoryName(o.getCategoryName())
                .variantLabel(o.getVariantLabel())
                .hsnCode(o.getHsnCode())
                .quantity(-qty)
                .unitPrice(o.getUnitPrice())
                .gstPercentage(o.getGstPercentage())
                .taxableAmount(taxable.negate())
                .gstAmount(gst.negate())
                .totalAmount(total.negate())
                .unitCost(o.getUnitCost())
                .costAmount(o.getUnitCost() != null ? money(o.getUnitCost().multiply(BigDecimal.valueOf(qty))).negate() : null)
                .orderId(o.getOrderId())
                .offlineSaleId(o.getOfflineSaleId())
                .returnId(returnId)
                .reversesEntryId(o.getId())
                .reversal(true)
                .build());
    }

    // ───────────────────────────────────────────────────────────────── helpers

    private SaleEntry entry(SalesChannel channel, LocalDate date, InventoryItem item, Long variantId, int qty,
                            BigDecimal unitPrice, BigDecimal gstPct, BigDecimal taxable, BigDecimal gst,
                            Long orderId, Long offlineSaleId) {
        BigDecimal unitCost = item != null ? item.getAverageCost() : null;
        return SaleEntry.builder()
                .channel(channel)
                .saleDate(date)
                .saleYear(date.getYear())
                .saleMonth(date.getMonthValue())
                .variantId(variantId)
                .productId(item != null ? item.getProductId() : null)
                .sku(item != null ? item.getSku() : String.valueOf(variantId))
                .productName(item != null ? item.getProductName() : null)
                .brandName(item != null ? item.getBrandName() : null)
                .categoryName(item != null ? item.getCategoryName() : null)
                .variantLabel(item != null ? item.getVariantLabel() : null)
                .hsnCode(item != null ? item.getHsnCode() : null)
                .quantity(qty)
                .unitPrice(unitPrice)
                .gstPercentage(money(gstPct))
                .taxableAmount(taxable)
                .gstAmount(gst)
                .totalAmount(taxable.add(gst))
                .unitCost(unitCost)
                .costAmount(unitCost != null ? money(unitCost.multiply(BigDecimal.valueOf(qty))) : null)
                .orderId(orderId)
                .offlineSaleId(offlineSaleId)
                .reversal(false)
                .build();
    }
}
