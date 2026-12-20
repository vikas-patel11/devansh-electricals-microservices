package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.ChallanRequests;
import com.devanshelectricals.inventory.dto.request.OfflineSaleRequest;
import com.devanshelectricals.inventory.dto.response.ChallanView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.OfflineSaleView;
import com.devanshelectricals.inventory.entity.*;
import com.devanshelectricals.inventory.enums.ChallanEnums.Direction;
import com.devanshelectricals.inventory.enums.ChallanEnums.Status;
import com.devanshelectricals.inventory.enums.PartyType;
import com.devanshelectricals.inventory.enums.StockMovementType;
import com.devanshelectricals.inventory.repository.ChallanRepository;
import com.devanshelectricals.inventory.repository.InventoryItemRepository;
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
import java.util.*;

import static com.devanshelectricals.inventory.sales.BusinessClock.HUNDRED;
import static com.devanshelectricals.inventory.sales.BusinessClock.money;

/**
 * Delivery challans: create (optionally moving stock), record goods coming
 * back, cancel, and convert to a bill. Every operation is one transaction —
 * the challan, its stock movements and any bill are saved together or not at all.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ChallanService {

    private static final String OUTWARD_PREFIX = "DC";
    private static final String INWARD_PREFIX = "RC";
    private static final BigDecimal DEFAULT_GST = new BigDecimal("18.00");

    private final ChallanRepository challans;
    private final InventoryItemRepository items;
    private final StockMovementRepository movements;
    private final AccountService accounts;
    private final DocumentNumbers numbers;
    private final OfflineSaleService offlineSales;

    // ───────────────────────────────────────────────────────────── create

    public ChallanView create(ChallanRequests.Create r, Long userId) {
        LocalDate date = r.challanDate() != null ? r.challanDate() : BusinessClock.today();
        if (r.returnable() && r.expectedReturnDate() != null && r.expectedReturnDate().isBefore(date)) {
            throw new BadRequestException("Expected return date can't be before the challan date");
        }

        Party party = null;
        if (r.partyId() != null) {
            if (r.partyType() == null) throw new BadRequestException("Say whether the account is a customer or a supplier");
            party = accounts.requireActive(r.partyType(), r.partyId());
        }
        String partyName = firstNonBlank(r.partyName(), party != null ? party.getName() : null);
        if (partyName == null) throw new BadRequestException("Enter the party name (who the goods go to / come from)");
        String gstin = upper(firstNonBlank(r.partyGstin(), party != null ? party.getGstin() : null));

        Challan c = Challan.builder()
                .challanDate(date)
                .direction(r.direction())
                .purpose(r.purpose())
                .status(Status.ISSUED)
                .partyType(party != null ? r.partyType() : null)
                .partyId(party != null ? party.getId() : null)
                .partyName(partyName)
                .partyAddress(firstNonBlank(r.partyAddress(), party != null ? party.getAddress() : null))
                .partyPhone(firstNonBlank(r.partyPhone(), party != null ? party.getPhone() : null))
                .partyGstin(gstin)
                .partyStateCode(firstNonBlank(r.partyStateCode(), party != null ? party.getStateCode() : null, gstin != null ? gstin.substring(0, 2) : null))
                .referenceNumber(blank(r.referenceNumber()))
                .vehicleNumber(upper(r.vehicleNumber()))
                .transporterName(blank(r.transporterName()))
                .ewayBillNumber(blank(r.ewayBillNumber()))
                .returnable(r.returnable())
                .expectedReturnDate(r.returnable() ? r.expectedReturnDate() : null)
                .affectsStock(r.affectsStock())
                .showRates(r.showRates())
                .withGst(r.withGst())
                .notes(blank(r.notes()))
                .createdBy(userId)
                .build();

        BigDecimal qtyTotal = BigDecimal.ZERO;
        BigDecimal taxable = BigDecimal.ZERO;
        BigDecimal gstTotal = BigDecimal.ZERO;
        List<ChallanLine> stockLines = new ArrayList<>();
        for (ChallanRequests.Line l : r.items()) {
            InventoryItem item = null;
            if (l.variantId() != null) {
                item = items.findByVariantId(l.variantId())
                        .orElseThrow(() -> new ResourceNotFoundException("Inventory", "variantId", l.variantId()));
                requireWhole(l.quantity(), item.getSku());
            }
            String description = firstNonBlank(l.description(), item != null ? title(item) : null);
            if (description == null) throw new BadRequestException("Every custom item needs a description");
            BigDecimal rate = money(l.rate() != null ? l.rate() : item != null && item.getSellingPrice() != null ? item.getSellingPrice() : BigDecimal.ZERO);
            BigDecimal gstPct = !r.withGst() ? BigDecimal.ZERO
                    : l.gstPercentage() != null ? l.gstPercentage()
                    : item != null && item.getGstPercentage() != null ? item.getGstPercentage() : DEFAULT_GST;
            BigDecimal amount = money(rate.multiply(l.quantity()));
            BigDecimal gst = money(amount.multiply(gstPct).divide(HUNDRED, 4, RoundingMode.HALF_UP));

            ChallanLine line = ChallanLine.builder()
                    .challan(c)
                    .variantId(l.variantId())
                    .sku(item != null ? item.getSku() : null)
                    .description(description)
                    .hsnCode(firstNonBlank(l.hsnCode(), item != null ? item.getHsnCode() : null))
                    .unit(firstNonBlank(l.unit(), "Pcs"))
                    .quantity(l.quantity().setScale(3, RoundingMode.HALF_UP))
                    .rate(rate)
                    .amount(amount)
                    .gstPercentage(money(gstPct))
                    .gstAmount(gst)
                    .returnedQuantity(BigDecimal.ZERO)
                    .build();
            c.getLines().add(line);
            if (item != null) stockLines.add(line);
            qtyTotal = qtyTotal.add(l.quantity());
            taxable = taxable.add(amount);
            gstTotal = gstTotal.add(gst);
        }
        c.setTotalQuantity(qtyTotal.setScale(3, RoundingMode.HALF_UP));
        c.setTaxableAmount(taxable);
        c.setGstAmount(gstTotal);
        c.setTotalAmount(taxable.add(gstTotal));

        String number = numbers.next(r.direction() == Direction.OUTWARD ? OUTWARD_PREFIX : INWARD_PREFIX, date);
        c.setChallanNumber(number);

        if (r.affectsStock()) {
            for (ChallanLine line : stockLines) {
                int q = line.getQuantity().intValueExact();
                if (r.direction() == Direction.OUTWARD) {
                    if (items.removeStock(line.getVariantId(), q) == 0) {
                        int have = items.findByVariantId(line.getVariantId()).map(InventoryItem::getAvailableQuantity).orElse(0);
                        throw new ConflictException("Only " + have + " of " + line.getSku() + " in stock (challan asks for " + q + ")");
                    }
                    movement(line.getVariantId(), StockMovementType.CHALLAN_OUT, q, "Challan " + number + " to " + partyName);
                } else {
                    items.addStock(line.getVariantId(), q);
                    movement(line.getVariantId(), StockMovementType.CHALLAN_IN, q, "Challan " + number + " from " + partyName);
                }
            }
        }
        Challan saved = challans.save(c);
        log.info("Challan {} created: {} {} to/from {}, {} line(s)", number, r.direction(), r.purpose(), partyName, c.getLines().size());
        return view(saved, true);
    }

    // ───────────────────────────────────────────────────────────── returns

    /** Goods that went out on a returnable challan come back (in part or in full). */
    public ChallanView recordReturn(Long id, ChallanRequests.Return r) {
        Challan c = findWithLines(id);
        if (c.getDirection() != Direction.OUTWARD || !c.isReturnable()) {
            throw new BadRequestException("Only returnable outward challans can have goods come back");
        }
        if (c.getStatus() == Status.CANCELLED || c.getStatus() == Status.BILLED || c.getStatus() == Status.RETURNED) {
            throw new BadRequestException("Challan " + c.getChallanNumber() + " is " + c.getStatus().name().toLowerCase(Locale.ROOT).replace('_', ' '));
        }
        Map<Long, ChallanLine> byId = new HashMap<>();
        c.getLines().forEach(l -> byId.put(l.getId(), l));
        Map<Long, BigDecimal> back = new LinkedHashMap<>();
        for (ChallanRequests.ReturnLine rl : r.items()) back.merge(rl.lineId(), rl.quantity(), BigDecimal::add);
        for (var e : back.entrySet()) {
            ChallanLine l = byId.get(e.getKey());
            if (l == null) throw new BadRequestException("Line " + e.getKey() + " is not on this challan");
            BigDecimal left = l.getQuantity().subtract(l.getReturnedQuantity());
            if (e.getValue().compareTo(left) > 0) {
                throw new BadRequestException("Only " + left.stripTrailingZeros().toPlainString() + " " + l.getUnit() + " of " + l.getDescription() + " is still out");
            }
            if (l.getVariantId() != null) requireWhole(e.getValue(), l.getSku());
        }
        String number = c.getChallanNumber();
        boolean moveStock = c.isAffectsStock();
        List<long[]> stockBack = new ArrayList<>();
        for (var e : back.entrySet()) {
            ChallanLine l = byId.get(e.getKey());
            if (moveStock && l.getVariantId() != null) stockBack.add(new long[]{l.getVariantId(), e.getValue().longValueExact()});
        }
        for (long[] sb : stockBack) {
            items.addStock(sb[0], (int) sb[1]);
            movement(sb[0], StockMovementType.CHALLAN_RETURN, (int) sb[1], "Returned on challan " + number
                    + (r.note() != null && !r.note().isBlank() ? ": " + r.note().trim() : ""));
        }
        // addStock() clears the persistence context; reload before updating.
        Challan fresh = findWithLines(id);
        for (ChallanLine l : fresh.getLines()) {
            BigDecimal q = back.get(l.getId());
            if (q != null) l.setReturnedQuantity(l.getReturnedQuantity().add(q).setScale(3, RoundingMode.HALF_UP));
        }
        boolean allBack = fresh.getLines().stream().allMatch(l -> l.getReturnedQuantity().compareTo(l.getQuantity()) >= 0);
        fresh.setStatus(allBack ? Status.RETURNED : Status.PARTIALLY_RETURNED);
        log.info("Goods returned on challan {}: {} line(s)", number, back.size());
        return view(challans.save(fresh), true);
    }

    // ───────────────────────────────────────────────────────────── cancel

    public ChallanView cancel(Long id, String reason) {
        Challan c = findWithLines(id);
        if (c.getStatus() == Status.CANCELLED) return view(c, true);
        if (c.getStatus() == Status.BILLED) {
            throw new BadRequestException("This challan was billed as " + c.getBillNumber() + ". Cancel or return that bill instead.");
        }
        String number = c.getChallanNumber();
        if (c.isAffectsStock()) {
            List<long[]> undo = new ArrayList<>();
            for (ChallanLine l : c.getLines()) {
                if (l.getVariantId() == null) continue;
                long still = l.getQuantity().subtract(l.getReturnedQuantity()).longValueExact();
                if (still > 0) undo.add(new long[]{l.getVariantId(), still});
            }
            for (long[] u : undo) {
                if (c.getDirection() == Direction.OUTWARD) {
                    items.addStock(u[0], (int) u[1]);
                    movement(u[0], StockMovementType.CHALLAN_CANCEL, (int) u[1], "Challan " + number + " cancelled: " + reason);
                } else if (items.removeStock(u[0], (int) u[1]) == 0) {
                    throw new ConflictException("Can't cancel: some goods received on " + number + " were already sold or moved");
                } else {
                    movement(u[0], StockMovementType.CHALLAN_CANCEL, (int) u[1], "Challan " + number + " cancelled: " + reason);
                }
            }
        }
        Challan fresh = findWithLines(id);
        fresh.setStatus(Status.CANCELLED);
        fresh.setCancelReason(reason);
        log.info("Challan {} cancelled: {}", number, reason);
        return view(challans.save(fresh), true);
    }

    // ───────────────────────────────────────────────────────────── convert to bill

    /** Bills the goods still with the customer (sent minus returned) as a counter bill. */
    public OfflineSaleView convertToBill(Long id, ChallanRequests.ConvertToBill r, Long userId) {
        Challan c = findWithLines(id);
        if (c.getDirection() != Direction.OUTWARD) throw new BadRequestException("Only outward challans can be billed");
        if (c.getStatus() == Status.BILLED || c.getStatus() == Status.CANCELLED || c.getStatus() == Status.RETURNED) {
            throw new BadRequestException("Challan " + c.getChallanNumber() + " can't be billed (" + c.getStatus().name().toLowerCase(Locale.ROOT) + ")");
        }
        boolean withGst = r.withGst() != null ? r.withGst() : c.isWithGst();
        List<OfflineSaleRequest.Line> billLines = new ArrayList<>();
        for (ChallanLine l : c.getLines()) {
            BigDecimal left = l.getQuantity().subtract(l.getReturnedQuantity());
            if (left.signum() <= 0) continue;
            if (l.getVariantId() == null) {
                throw new BadRequestException("'" + l.getDescription() + "' isn't a stocked product, so it can't go on a bill. Return it on the challan first.");
            }
            BigDecimal gstPct = withGst ? (l.getGstPercentage().signum() > 0 ? l.getGstPercentage() : DEFAULT_GST) : BigDecimal.ZERO;
            BigDecimal priceIncl = money(l.getRate().multiply(BigDecimal.ONE.add(gstPct.divide(HUNDRED, 6, RoundingMode.HALF_UP))));
            billLines.add(new OfflineSaleRequest.Line(l.getVariantId(), left.intValueExact(), priceIncl, withGst ? gstPct : null));
        }
        if (billLines.isEmpty()) throw new BadRequestException("Nothing left on this challan to bill");

        Long customerId = c.getPartyType() == PartyType.CUSTOMER ? c.getPartyId() : null;
        OfflineSaleRequest req = new OfflineSaleRequest(c.getPartyName(), c.getPartyPhone(), r.paymentMode(), null,
                "Against challan " + c.getChallanNumber(), billLines, customerId,
                withGst ? c.getPartyGstin() : null, withGst ? c.getPartyStateCode() : null, r.amountPaid(), withGst);
        // Stock already left on the challan when it moved stock; otherwise the bill takes it now.
        OfflineSaleView bill = offlineSales.create(req, userId, c.isAffectsStock());

        Challan fresh = findWithLines(id);
        fresh.setStatus(Status.BILLED);
        fresh.setOfflineSaleId(bill.id());
        fresh.setBillNumber(bill.billNumber());
        challans.save(fresh);
        log.info("Challan {} billed as {}", fresh.getChallanNumber(), bill.billNumber());
        return bill;
    }

    // ───────────────────────────────────────────────────────────── reads

    @Transactional(readOnly = true)
    public ChallanView get(Long id) {
        return view(findWithLines(id), true);
    }

    @Transactional(readOnly = true)
    public PagedResponse<ChallanView> list(LocalDate from, LocalDate to, String direction, String status, String search, int page, int size) {
        Collection<Direction> dirs = direction == null || direction.isBlank() || direction.equalsIgnoreCase("ALL")
                ? EnumSet.allOf(Direction.class) : EnumSet.of(parse(Direction.class, direction));
        Collection<Status> sts = status == null || status.isBlank() || status.equalsIgnoreCase("ALL")
                ? EnumSet.allOf(Status.class)
                : status.equalsIgnoreCase("OPEN") ? EnumSet.of(Status.ISSUED, Status.PARTIALLY_RETURNED)
                : EnumSet.of(parse(Status.class, status));
        var result = challans.search(from, to, dirs, sts, OfflineSaleService.likePattern(search),
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "challanDate").and(Sort.by(Sort.Direction.DESC, "id"))));
        return OfflineSaleService.paged(result.map(ch -> view(ch, false)));
    }

    // ───────────────────────────────────────────────────────────── helpers

    private Challan findWithLines(Long id) {
        return challans.findWithLinesById(id).orElseThrow(() -> new ResourceNotFoundException("Challan", "id", id));
    }

    private void movement(Long variantId, StockMovementType type, int qty, String note) {
        movements.save(StockMovement.builder().variantId(variantId).type(type).quantity(qty)
                .note(note.length() > 255 ? note.substring(0, 255) : note).build());
    }

    private static void requireWhole(BigDecimal q, String sku) {
        if (q.stripTrailingZeros().scale() > 0) {
            throw new BadRequestException("Stocked item " + sku + " must be a whole number of units");
        }
    }

    private static String title(InventoryItem i) {
        String t = String.join(" · ", Arrays.stream(new String[]{i.getBrandName(), i.getProductName(), i.getVariantLabel()})
                .filter(s -> s != null && !s.isBlank()).toList());
        return t.isBlank() ? i.getSku() : t;
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String v) {
        try {
            return Enum.valueOf(type, v.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unknown " + type.getSimpleName().toLowerCase(Locale.ROOT) + " '" + v + "'");
        }
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String upper(String s) {
        return s == null || s.isBlank() ? null : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) if (v != null && !v.isBlank()) return v.trim();
        return null;
    }

    static ChallanView view(Challan c, boolean withLines) {
        return new ChallanView(c.getId(), c.getChallanNumber(), c.getChallanDate(), c.getDirection().name(), c.getPurpose().name(),
                c.getStatus().name(), c.getPartyType() != null ? c.getPartyType().name() : null, c.getPartyId(), c.getPartyName(),
                c.getPartyAddress(), c.getPartyPhone(), c.getPartyGstin(), c.getPartyStateCode(), c.getReferenceNumber(),
                c.getVehicleNumber(), c.getTransporterName(), c.getEwayBillNumber(), c.isReturnable(), c.getExpectedReturnDate(),
                c.isAffectsStock(), c.isShowRates(), c.isWithGst(), c.getTotalQuantity(), c.getTaxableAmount(), c.getGstAmount(),
                c.getTotalAmount(), c.getNotes(), c.getCancelReason(), c.getOfflineSaleId(), c.getBillNumber(), c.getCreatedAt(),
                withLines ? c.getLines().stream().map(l -> new ChallanView.Line(l.getId(), l.getVariantId(), l.getSku(),
                        l.getDescription(), l.getHsnCode(), l.getUnit(), l.getQuantity(), l.getRate(), l.getAmount(),
                        l.getGstPercentage(), l.getGstAmount(), l.getReturnedQuantity())).toList() : null);
    }
}
