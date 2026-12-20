package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.OfflineSaleRequest;
import com.devanshelectricals.inventory.dto.request.SaleReturnRequest;
import com.devanshelectricals.inventory.dto.response.SalesDtos.OfflineSaleView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.SaleLine;
import com.devanshelectricals.inventory.dto.response.SalesDtos.SaleReturnView;
import com.devanshelectricals.inventory.entity.*;
import com.devanshelectricals.inventory.enums.*;
import com.devanshelectricals.inventory.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;

import static com.devanshelectricals.inventory.sales.BusinessClock.money;

/**
 * Shop-counter billing (GST tax invoices), partial returns (credit notes),
 * bill cancellation, and the combined sales ledger.
 *
 * <p>Bills linked to a customer account post to that account: the bill total
 * as a debit and anything paid at the counter as a payment, so the
 * customer's statement shows every purchase and only the unpaid part stays
 * as udhaar.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class OfflineSaleService {

    /** Product Service's default GST rate, used when a variant's rate hasn't been synced yet. */
    private static final BigDecimal DEFAULT_GST = new BigDecimal("18.00");

    private final OfflineSaleRepository offlineSales;
    private final SaleEntryRepository saleEntries;
    private final SaleReturnRepository returns;
    private final InventoryItemRepository items;
    private final StockMovementRepository movements;
    private final SaleRecorder recorder;
    private final AccountService accounts;
    private final DocumentNumbers numbers;
    private final ShopSettingsService settings;

    // ───────────────────────────────────────────────────────────── create

    /**
     * Creates the bill, takes the stock off the shelf, writes the sales ledger
     * and the customer's account, all in one transaction: if any line lacks
     * stock, nothing is saved (and the invoice number is not used up).
     */
    public OfflineSaleView create(OfflineSaleRequest req, Long userId) {
        return create(req, userId, false);
    }

    /**
     * @param stockAlreadyOut true when billing goods that already left the
     *                        shelf on a delivery challan, so stock isn't taken twice
     */
    public OfflineSaleView create(OfflineSaleRequest req, Long userId, boolean stockAlreadyOut) {
        LocalDate date = req.saleDate() != null ? req.saleDate() : BusinessClock.today();

        Party customer = req.customerId() != null ? accounts.requireActive(PartyType.CUSTOMER, req.customerId()) : null;
        if (req.paymentMode() == PaymentMode.CREDIT && customer == null) {
            throw new BadRequestException("Choose the customer's account for a credit (udhaar) bill");
        }
        if (req.paymentMode() != PaymentMode.CREDIT && req.amountPaid() != null) {
            throw new BadRequestException("'Paid now' only applies to credit bills");
        }

        ShopSettings shop = settings.current();
        String gstin = upper(blankToNull(req.customerGstin()) != null ? req.customerGstin() : customer != null ? customer.getGstin() : null);
        String pos = firstNonBlank(req.placeOfSupply(), customer != null ? customer.getStateCode() : null,
                gstin != null ? gstin.substring(0, 2) : null, shop.getStateCode());
        boolean interState = pos != null && shop.getStateCode() != null && !pos.equals(shop.getStateCode());

        boolean withGst = Boolean.TRUE.equals(req.withGst());
        String billNumber = numbers.next(withGst ? settings.invoicePrefix() : settings.nonGstPrefix(), date);
        OfflineSale sale = offlineSales.save(OfflineSale.builder()
                .billNumber(billNumber)
                .saleDate(date)
                .customerId(customer != null ? customer.getId() : null)
                .customerName(firstNonBlank(req.customerName(), customer != null ? customer.getName() : null))
                .customerPhone(firstNonBlank(req.customerPhone(), customer != null ? customer.getPhone() : null))
                .customerGstin(gstin)
                .placeOfSupply(pos)
                .interState(withGst && interState)
                .withGst(withGst)
                .paymentMode(req.paymentMode())
                .note(blankToNull(req.note()))
                .itemCount(0)
                .taxableAmount(BigDecimal.ZERO)
                .gstAmount(BigDecimal.ZERO)
                .totalAmount(BigDecimal.ZERO)
                .returnedAmount(BigDecimal.ZERO)
                .createdBy(userId)
                .build());
        Long saleId = sale.getId();

        List<SaleEntry> lines = new ArrayList<>();
        int units = 0;
        for (OfflineSaleRequest.Line line : req.items()) {
            InventoryItem item = items.findByVariantId(line.variantId())
                    .orElseThrow(() -> new ResourceNotFoundException("Inventory", "variantId", line.variantId()));
            if (!stockAlreadyOut) {
                // Atomic "only if enough on the shelf": never oversells, even with the website selling at the same time.
                if (items.removeStock(line.variantId(), line.quantity()) == 0) {
                    throw new ConflictException("Only " + item.getAvailableQuantity() + " of " + item.getSku()
                            + " in stock (bill asks for " + line.quantity() + ")");
                }
                movements.save(StockMovement.builder()
                        .variantId(line.variantId())
                        .type(StockMovementType.OFFLINE_SALE)
                        .quantity(line.quantity())
                        .note("Counter bill " + billNumber)
                        .build());
            }

            BigDecimal gst = !withGst ? BigDecimal.ZERO
                    : line.gstPercentage() != null ? line.gstPercentage()
                    : item.getGstPercentage() != null ? item.getGstPercentage() : DEFAULT_GST;
            lines.add(recorder.recordOffline(saleId, date, item, line.quantity(), line.pricePerUnit(), gst));
            units += line.quantity();
        }

        BigDecimal total = sum(lines, SaleEntry::getTotalAmount);
        BigDecimal paid = req.paymentMode() == PaymentMode.CREDIT
                ? money(req.amountPaid() != null ? req.amountPaid() : BigDecimal.ZERO)
                : total;
        if (paid.compareTo(total) > 0) {
            throw new BadRequestException("'Paid now' (" + paid + ") is more than the bill total (" + total + ")");
        }

        // removeStock() clears the persistence context, so work on a fresh copy of the bill.
        OfflineSale fresh = offlineSales.findById(saleId).orElseThrow();
        fresh.setItemCount(units);
        fresh.setTaxableAmount(sum(lines, SaleEntry::getTaxableAmount));
        fresh.setGstAmount(sum(lines, SaleEntry::getGstAmount));
        fresh.setTotalAmount(total);
        fresh.setAmountPaid(paid);
        fresh = offlineSales.save(fresh);

        if (customer != null) {
            accounts.post(customer.getId(), AccountEntryType.SALE, total, date, null, "BILL", saleId, billNumber, null, userId);
            if (paid.signum() > 0) {
                PaymentMode mode = req.paymentMode() == PaymentMode.CREDIT ? PaymentMode.CASH : req.paymentMode();
                accounts.post(customer.getId(), AccountEntryType.PAYMENT_RECEIVED, paid.negate(), date, mode, "BILL", saleId,
                        billNumber, "Paid at the counter", userId);
            }
        }
        log.info("Counter bill {} created: {} unit(s), total {}, paid {}", billNumber, units, total, paid);
        return detail(saleId);
    }

    // ───────────────────────────────────────────────────────────── returns

    /**
     * Some items come back: they go back on the shelf, the sale is reversed
     * in today's reports (as a credit note), and the money goes back either
     * in cash/UPI/... or onto the customer's account.
     */
    public OfflineSaleView createReturn(Long saleId, SaleReturnRequest req, Long userId) {
        OfflineSale sale = find(saleId);
        if (sale.getStatus() == OfflineSaleStatus.VOIDED || sale.getStatus() == OfflineSaleStatus.RETURNED) {
            throw new BadRequestException("Nothing left to return on bill " + sale.getBillNumber());
        }
        if (req.refundMode() == RefundMode.ACCOUNT && sale.getCustomerId() == null) {
            throw new BadRequestException("This bill isn't on a customer account; refund in cash, UPI, card or bank instead");
        }

        Map<Long, SaleEntry> originals = new HashMap<>();
        for (SaleEntry e : saleEntries.findByOfflineSaleIdAndReversalFalse(saleId)) originals.put(e.getId(), e);
        Map<Long, Long> alreadyBack = reversedUnits(saleId);
        Map<Long, Integer> requested = new LinkedHashMap<>();
        for (SaleReturnRequest.Line l : req.items()) requested.merge(l.saleLineId(), l.quantity(), Integer::sum);

        for (var r : requested.entrySet()) {
            SaleEntry o = originals.get(r.getKey());
            if (o == null) throw new BadRequestException("Line " + r.getKey() + " is not on bill " + sale.getBillNumber());
            long left = o.getQuantity() - alreadyBack.getOrDefault(o.getId(), 0L);
            if (r.getValue() > left) {
                throw new BadRequestException("Only " + left + " of " + o.getSku() + " can still be returned");
            }
        }

        LocalDate today = BusinessClock.today();
        String number = numbers.next(settings.creditNotePrefix(), today);
        SaleReturn ret = returns.save(SaleReturn.builder()
                .returnNumber(number)
                .offlineSaleId(saleId)
                .returnDate(today)
                .refundMode(req.refundMode())
                .reason(req.reason().trim())
                .itemCount(0)
                .taxableAmount(BigDecimal.ZERO)
                .gstAmount(BigDecimal.ZERO)
                .totalAmount(BigDecimal.ZERO)
                .createdBy(userId)
                .build());

        List<SaleEntry> rows = new ArrayList<>();
        int units = 0;
        for (var r : requested.entrySet()) {
            SaleEntry o = originals.get(r.getKey());
            rows.add(recorder.reversePartial(o, r.getValue(), ret.getId()));
            items.addStock(o.getVariantId(), r.getValue());
            movements.save(StockMovement.builder()
                    .variantId(o.getVariantId())
                    .type(StockMovementType.OFFLINE_RETURN)
                    .quantity(r.getValue())
                    .note("Return " + number + " on bill " + sale.getBillNumber())
                    .build());
            units += r.getValue();
        }
        BigDecimal total = sum(rows, SaleEntry::getTotalAmount).negate();

        // addStock() clears the persistence context; reload before updating.
        SaleReturn freshRet = returns.findById(ret.getId()).orElseThrow();
        freshRet.setItemCount(units);
        freshRet.setTaxableAmount(sum(rows, SaleEntry::getTaxableAmount).negate());
        freshRet.setGstAmount(sum(rows, SaleEntry::getGstAmount).negate());
        freshRet.setTotalAmount(total);
        returns.save(freshRet);

        OfflineSale freshSale = find(saleId);
        freshSale.setReturnedAmount(money(BusinessClock.orZero(freshSale.getReturnedAmount()).add(total)));
        freshSale.setStatus(fullyReversed(saleId) ? OfflineSaleStatus.RETURNED : OfflineSaleStatus.PARTIALLY_RETURNED);
        offlineSales.save(freshSale);

        if (sale.getCustomerId() != null) {
            accounts.post(sale.getCustomerId(), AccountEntryType.SALE_RETURN, total.negate(), today, null, "RETURN",
                    ret.getId(), number, req.reason(), userId);
            if (req.refundMode() != RefundMode.ACCOUNT) {
                accounts.post(sale.getCustomerId(), AccountEntryType.REFUND_PAID, total, today,
                        PaymentMode.valueOf(req.refundMode().name()), "RETURN", ret.getId(), number, "Refund for returned items", userId);
            }
        }
        log.info("Return {} on bill {}: {} unit(s), {} refunded via {}", number, sale.getBillNumber(), units, total, req.refundMode());
        return detail(saleId);
    }

    // ───────────────────────────────────────────────────────────── cancel

    /** Cancels a bill (wrong entry): whatever is still sold goes back on the shelf and is reversed today. */
    public OfflineSaleView voidSale(Long id, String reason, Long userId) {
        OfflineSale sale = find(id);
        if (sale.getStatus() == OfflineSaleStatus.VOIDED) {
            return detail(id);
        }
        List<SaleEntry> reversals = recorder.reverseOffline(id);
        for (SaleEntry r : reversals) {
            int units = -r.getQuantity();
            items.addStock(r.getVariantId(), units);
            movements.save(StockMovement.builder()
                    .variantId(r.getVariantId())
                    .type(StockMovementType.OFFLINE_SALE_VOID)
                    .quantity(units)
                    .note("Bill " + sale.getBillNumber() + " cancelled: " + reason)
                    .build());
        }
        BigDecimal reversedTotal = sum(reversals, SaleEntry::getTotalAmount).negate();
        OfflineSale fresh = find(id);
        fresh.setStatus(OfflineSaleStatus.VOIDED);
        fresh.setVoidReason(reason);
        fresh.setVoidedAt(LocalDateTime.now(BusinessClock.ZONE));
        offlineSales.save(fresh);
        if (fresh.getCustomerId() != null && reversedTotal.signum() > 0) {
            // Any money already paid on this bill now sits on the account as an advance (negative balance).
            accounts.post(fresh.getCustomerId(), AccountEntryType.SALE_CANCELLED, reversedTotal.negate(), BusinessClock.today(),
                    null, "BILL", id, fresh.getBillNumber(), reason, userId);
        }
        log.info("Counter bill {} voided: {}", fresh.getBillNumber(), reason);
        return detail(id);
    }

    // ───────────────────────────────────────────────────────────── reads

    @Transactional(readOnly = true)
    public OfflineSaleView detail(Long id) {
        OfflineSale s = find(id);
        List<SaleEntry> all = saleEntries.findByOfflineSaleIdOrderByIdAsc(id);
        Map<Long, Long> back = reversedUnits(id);
        boolean open = s.getStatus() != OfflineSaleStatus.VOIDED;
        List<SaleLine> lines = all.stream().map(e -> line(e,
                e.isReversal() ? null : open ? (int) (e.getQuantity() - back.getOrDefault(e.getId(), 0L)) : 0)).toList();
        List<SaleReturnView> rets = returns.findByOfflineSaleIdOrderByIdAsc(id).stream().map(r -> new SaleReturnView(
                r.getId(), r.getReturnNumber(), r.getOfflineSaleId(), r.getReturnDate(), r.getRefundMode().name(),
                r.getItemCount(), r.getTaxableAmount(), r.getGstAmount(), r.getTotalAmount(), r.getReason(), r.getCreatedAt(),
                all.stream().filter(e -> r.getId().equals(e.getReturnId())).map(e -> line(e, null)).toList())).toList();
        return view(s, lines, rets);
    }

    @Transactional(readOnly = true)
    public PagedResponse<OfflineSaleView> list(LocalDate from, LocalDate to, String search, int page, int size) {
        var result = offlineSales.search(from, to, likePattern(search),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return paged(result.map(s -> view(s, null, null)));
    }

    /** Every sale line, online and offline (reversals included), newest first. */
    @Transactional(readOnly = true)
    public PagedResponse<SaleLine> ledger(LocalDate from, LocalDate to, String channel, String search, int page, int size) {
        Collection<SalesChannel> channels = channels(channel);
        var result = saleEntries.ledger(from, to, channels, likePattern(search),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        return paged(result.map(e -> line(e, null)));
    }

    // ───────────────────────────────────────────────────────────── helpers

    private Map<Long, Long> reversedUnits(Long saleId) {
        Map<Long, Long> m = new HashMap<>();
        for (Object[] r : saleEntries.reversedUnitsByLine(saleId)) m.put((Long) r[0], ((Number) r[1]).longValue());
        return m;
    }

    private boolean fullyReversed(Long saleId) {
        Map<Long, Long> back = reversedUnits(saleId);
        return saleEntries.findByOfflineSaleIdAndReversalFalse(saleId).stream()
                .allMatch(o -> back.getOrDefault(o.getId(), 0L) >= o.getQuantity());
    }

    static Collection<SalesChannel> channels(String channel) {
        if (channel == null || channel.isBlank() || channel.equalsIgnoreCase("ALL")) {
            return EnumSet.allOf(SalesChannel.class);
        }
        try {
            return EnumSet.of(SalesChannel.valueOf(channel.trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("channel must be ALL, ONLINE or OFFLINE");
        }
    }

    static String likePattern(String search) {
        if (search == null || search.isBlank()) return "%";
        String s = search.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + s + "%";
    }

    static <T> PagedResponse<T> paged(org.springframework.data.domain.Page<T> p) {
        return PagedResponse.<T>builder()
                .content(p.getContent())
                .pageNo(p.getNumber())
                .pageSize(p.getSize())
                .totalElements(p.getTotalElements())
                .totalPages(p.getTotalPages())
                .last(p.isLast())
                .build();
    }

    static SaleLine line(SaleEntry e, Integer returnable) {
        return new SaleLine(e.getId(), e.getChannel().name(), e.getSaleDate(), e.getVariantId(), e.getProductId(),
                e.getSku(), e.getProductName(), e.getBrandName(), e.getCategoryName(), e.getVariantLabel(),
                e.getQuantity(), e.getUnitPrice(), e.getGstPercentage(), e.getTaxableAmount(), e.getGstAmount(),
                e.getTotalAmount(), e.getOrderId(), e.getOfflineSaleId(), e.isReversal(), e.getCreatedAt(),
                e.getHsnCode(), e.getReturnId(), e.getReversesEntryId(), returnable);
    }

    private OfflineSaleView view(OfflineSale s, List<SaleLine> lines, List<SaleReturnView> rets) {
        return new OfflineSaleView(s.getId(), s.getBillNumber(), s.getSaleDate(), s.getCustomerName(), s.getCustomerPhone(),
                s.getPaymentMode().name(), s.getItemCount(), s.getTaxableAmount(), s.getGstAmount(), s.getTotalAmount(),
                s.getStatus().name(), s.getNote(), s.getVoidReason(), s.getVoidedAt(), s.getCreatedAt(), lines,
                s.getCustomerId(), s.getCustomerGstin(), s.getPlaceOfSupply(), s.getInterState(),
                s.getAmountPaid() != null ? s.getAmountPaid() : s.getTotalAmount(),
                BusinessClock.orZero(s.getReturnedAmount()), rets, !Boolean.FALSE.equals(s.getWithGst()));
    }

    private OfflineSale find(Long id) {
        return offlineSales.findById(id).orElseThrow(() -> new ResourceNotFoundException("Bill", "id", id));
    }

    private static BigDecimal sum(List<SaleEntry> lines, Function<SaleEntry, BigDecimal> f) {
        return lines.stream().map(f).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String upper(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }
}
