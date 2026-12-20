package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.PurchaseRequest;
import com.devanshelectricals.inventory.dto.response.SalesDtos.PurchaseLineView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.PurchaseView;
import com.devanshelectricals.inventory.entity.*;
import com.devanshelectricals.inventory.enums.AccountEntryType;
import com.devanshelectricals.inventory.enums.PartyType;
import com.devanshelectricals.inventory.enums.PaymentMode;
import com.devanshelectricals.inventory.enums.StockMovementType;
import com.devanshelectricals.inventory.repository.InventoryItemRepository;
import com.devanshelectricals.inventory.repository.PurchaseRepository;
import com.devanshelectricals.inventory.repository.StockMovementRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import static com.devanshelectricals.inventory.sales.BusinessClock.HUNDRED;
import static com.devanshelectricals.inventory.sales.BusinessClock.money;

/**
 * Goods bought from suppliers: adds stock, keeps each variant's weighted-average
 * cost up to date, and posts the bill (and any payment) to the supplier's account.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class PurchaseService {

    private static final BigDecimal DEFAULT_GST = new BigDecimal("18.00");

    private final PurchaseRepository purchases;
    private final InventoryItemRepository items;
    private final StockMovementRepository movements;
    private final AccountService accounts;

    public PurchaseView create(PurchaseRequest req, Long userId) {
        Party supplier;
        if (req.supplierId() != null) {
            supplier = accounts.requireActive(PartyType.SUPPLIER, req.supplierId());
        } else if (req.supplierName() != null && !req.supplierName().isBlank()) {
            supplier = accounts.supplierByName(req.supplierName());
        } else {
            throw new BadRequestException("Choose a supplier");
        }

        LocalDate date = req.purchaseDate() != null ? req.purchaseDate() : BusinessClock.today();
        boolean withGst = Boolean.TRUE.equals(req.withGst());
        Purchase purchase = Purchase.builder()
                .supplierId(supplier.getId())
                .supplierName(supplier.getName())
                .supplierInvoiceNumber(blankToNull(req.supplierInvoiceNumber()))
                .purchaseDate(date)
                .note(blankToNull(req.note()))
                .createdBy(userId)
                .itemCount(0)
                .totalAmount(BigDecimal.ZERO)
                .withGst(withGst)
                .build();

        String ref = "Purchase from " + supplier.getName()
                + (purchase.getSupplierInvoiceNumber() != null ? " (inv " + purchase.getSupplierInvoiceNumber() + ")" : "");
        int units = 0;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal gstTotal = BigDecimal.ZERO;

        for (PurchaseRequest.Line line : req.items()) {
            // Row lock: quantity and average cost are read and written together.
            InventoryItem item = items.findForUpdate(line.variantId())
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory", "variantId", line.variantId()));
            int qty = line.quantity();
            BigDecimal cost = money(line.unitCost());

            int onHand = Math.max(0, item.totalQuantity());
            BigDecimal oldAvg = item.getAverageCost();
            BigDecimal newAvg = (oldAvg == null || onHand == 0)
                    ? cost
                    : oldAvg.multiply(BigDecimal.valueOf(onHand)).add(cost.multiply(BigDecimal.valueOf(qty)))
                            .divide(BigDecimal.valueOf(onHand + qty), 2, RoundingMode.HALF_UP);

            item.setAvailableQuantity(item.getAvailableQuantity() + qty);
            item.setAverageCost(newAvg);
            item.setLastPurchaseCost(cost);

            BigDecimal lineTotal = money(cost.multiply(BigDecimal.valueOf(qty)));
            BigDecimal gstPct = !withGst ? BigDecimal.ZERO
                    : line.gstPercentage() != null ? line.gstPercentage()
                    : item.getGstPercentage() != null ? item.getGstPercentage() : DEFAULT_GST;
            BigDecimal lineGst = money(lineTotal.multiply(gstPct).divide(HUNDRED, 4, RoundingMode.HALF_UP));
            purchase.getLines().add(PurchaseLine.builder()
                    .purchase(purchase)
                    .variantId(item.getVariantId())
                    .sku(item.getSku())
                    .productName(item.getProductName())
                    .variantLabel(item.getVariantLabel())
                    .quantity(qty)
                    .unitCost(cost)
                    .lineTotal(lineTotal)
                    .gstPercentage(money(gstPct))
                    .gstAmount(lineGst)
                    .build());
            movements.save(StockMovement.builder()
                    .variantId(item.getVariantId())
                    .type(StockMovementType.PURCHASE)
                    .quantity(qty)
                    .note(truncate(ref, 255))
                    .build());
            units += qty;
            total = total.add(lineTotal);
            gstTotal = gstTotal.add(lineGst);
        }

        BigDecimal grand = total.add(gstTotal);
        BigDecimal paid = money(req.amountPaid() != null ? req.amountPaid() : BigDecimal.ZERO);
        if (paid.compareTo(grand) > 0) {
            throw new BadRequestException("Amount paid (" + paid + ") is more than the bill total (" + grand + ")");
        }
        purchase.setItemCount(units);
        purchase.setTotalAmount(total);
        purchase.setGstAmount(gstTotal);
        purchase.setGrandTotal(grand);
        purchase.setAmountPaid(paid);
        Purchase saved = purchases.save(purchase);

        String refNo = saved.getSupplierInvoiceNumber() != null ? saved.getSupplierInvoiceNumber() : "Purchase #" + saved.getId();
        accounts.post(supplier.getId(), AccountEntryType.PURCHASE, grand, date, null, "PURCHASE", saved.getId(), refNo, null, userId);
        if (paid.signum() > 0) {
            accounts.post(supplier.getId(), AccountEntryType.PAYMENT_MADE, paid.negate(), date,
                    req.paymentMode() != null ? req.paymentMode() : PaymentMode.CASH, "PURCHASE", saved.getId(), refNo,
                    "Paid on delivery", userId);
        }
        log.info("Purchase #{} recorded from {}: {} unit(s), {} + GST {}, paid {}", saved.getId(), supplier.getName(), units, total, gstTotal, paid);
        return view(saved, true);
    }

    @Transactional(readOnly = true)
    public PurchaseView detail(Long id) {
        return view(purchases.findWithLinesById(id).orElseThrow(() -> new ResourceNotFoundException("Purchase", "id", id)), true);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PurchaseView> list(LocalDate from, LocalDate to, String search, Long supplierId, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "purchaseDate").and(Sort.by(Sort.Direction.DESC, "id")));
        var result = supplierId != null
                ? purchases.findBySupplierIdAndPurchaseDateBetween(supplierId, from, to, pageable)
                : purchases.search(from, to, OfflineSaleService.likePattern(search), pageable);
        return OfflineSaleService.paged(result.map(p -> view(p, false)));
    }

    private PurchaseView view(Purchase p, boolean withLines) {
        BigDecimal gst = BusinessClock.orZero(p.getGstAmount());
        return new PurchaseView(p.getId(), p.getSupplierName(), p.getSupplierInvoiceNumber(), p.getPurchaseDate(),
                p.getItemCount(), p.getTotalAmount(), p.getNote(), p.getCreatedAt(),
                withLines ? p.getLines().stream().map(l -> new PurchaseLineView(l.getVariantId(), l.getSku(),
                        l.getProductName(), l.getVariantLabel(), l.getQuantity(), l.getUnitCost(), l.getLineTotal(),
                        l.getGstPercentage(), l.getGstAmount())).toList() : null,
                p.getSupplierId(), gst,
                p.getGrandTotal() != null ? p.getGrandTotal() : p.getTotalAmount().add(gst),
                p.getAmountPaid(),
                !Boolean.FALSE.equals(p.getWithGst()));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
