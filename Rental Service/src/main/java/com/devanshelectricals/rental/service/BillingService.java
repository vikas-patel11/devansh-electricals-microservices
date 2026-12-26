package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.config.RentalProperties;
import com.devanshelectricals.rental.dto.RentalRequests.ChargeRequest;
import com.devanshelectricals.rental.dto.RentalRequests.PaymentRequest;
import com.devanshelectricals.rental.dto.RentalResponses.*;
import com.devanshelectricals.rental.entity.*;
import com.devanshelectricals.rental.enums.*;
import com.devanshelectricals.rental.event.RentalNotifier;
import com.devanshelectricals.rental.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;

import static com.devanshelectricals.rental.service.PropertyService.RUNNING;
import static com.devanshelectricals.rental.service.PropertyService.blankToNull;

/**
 * Rent invoices and collections.
 *
 * <ul>
 *   <li>Each started lease-month cycle is billed in full. Generation is idempotent
 *       (unique lease+cycle-start month).</li>
 *   <li>Payments settle the lease account's open invoices oldest-due first; the
 *       remainder is an advance that later invoices use up automatically.</li>
 *   <li>An invoice turns OVERDUE after due date + grace days; the lease's late fee is
 *       added once at that point.</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BillingService {

    static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter DAY_LABEL = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final LeaseRepository leases;
    private final RentInvoiceRepository invoices;
    private final RentChangeRepository rentChanges;
    private final RentPaymentRepository payments;
    private final PaymentAllocationRepository allocations;
    private final DepositTransactionRepository deposits;
    private final LeaseLedger ledger;
    private final RentalNotifier notifier;
    private final RentalProperties properties;
    private final Clock clock;
    private final PlatformTransactionManager transactionManager;

    LocalDate today() {
        return LocalDate.now(clock);
    }

    // ───────────────────────────────────────────── generation

    /** Raises the month's rent invoice for every running lease, each in its own transaction. */
    public GenerateResult generateForMonth(YearMonth month) {
        return generateForLeases(month, false);
    }

    /** Raises the cycle containing today for every running lease. */
    public GenerateResult generateForCurrentCycles() {
        return generateForLeases(YearMonth.from(today()), true);
    }

    private GenerateResult generateForLeases(YearMonth month, boolean currentCycles) {
        LocalDate today = today();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        List<Long> ids = tx.execute(s -> leases.findByStatusIn(RUNNING).stream().map(Lease::getId).toList());
        int created = 0, skipped = 0, failed = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            try {
                Boolean made = tx.execute(s -> {
                    Lease lease = leases.findById(id).orElseThrow();
                    YearMonth cycleMonth = currentCycles ? currentCycleMonth(lease.getStartDate(), today) : month;
                    return generateForLease(lease, cycleMonth, today) != null;
                });
                if (Boolean.TRUE.equals(made)) created++;
                else skipped++;
            } catch (Exception ex) {
                failed++;
                log.error("Could not raise {} rent invoice for leaseId={}", month, id, ex);
            }
        }
        if (created > 0 || failed > 0) {
            log.info("Rent invoices for {}: created={}, skipped={}, failed={}", month, created, skipped, failed);
        }
        return new GenerateResult(month.toString(), created, skipped, failed);
    }

    /** @return the new invoice, or null if the lease isn't billable that month or already has one. */
    RentInvoice generateForLease(Lease lease, YearMonth month, LocalDate today) {
        return generate(lease, month, today, true);
    }

    RentInvoice generateCurrentCycle(Lease lease, LocalDate today) {
        return generateForLease(lease, currentCycleMonth(lease.getStartDate(), today), today);
    }

    static LocalDate cycleStart(LocalDate leaseStart, YearMonth month) {
        return month.atDay(Math.min(leaseStart.getDayOfMonth(), month.lengthOfMonth()));
    }

    private static YearMonth currentCycleMonth(LocalDate leaseStart, LocalDate date) {
        YearMonth month = YearMonth.from(date);
        return date.isBefore(cycleStart(leaseStart, month)) ? month.minusMonths(1) : month;
    }

    private RentInvoice generate(Lease lease, YearMonth month, LocalDate today, boolean requireRunning) {
        return generate(lease, month, today, requireRunning, null, false);
    }

    RentInvoice generate(Lease lease, YearMonth month, LocalDate today, boolean requireRunning, BigDecimal rent, boolean noNotify) {
        if ((requireRunning && !lease.isRunning())
                || invoices.existsByLeaseIdAndPeriodMonthAndType(lease.getId(), month.toString(), InvoiceType.RENT)) {
            return null;
        }
        LocalDate start = cycleStart(lease.getStartDate(), month);
        LocalDate end = min(cycleStart(lease.getStartDate(), month.plusMonths(1)).minusDays(1), lease.getEndDate());
        if (start.isBefore(lease.getStartDate()) || start.isAfter(today) || start.isAfter(lease.lastBillableDay())) {
            return null;
        }
        if (invoices.existsOverlappingRent(lease.getId(), start, end)) {
            throw new BadRequestException("An existing rent invoice overlaps the cycle starting " + start + ". Review it before raising another invoice.");
        }
        BigDecimal base = rent == null ? scheduledRent(lease, start) : Money.nz(rent);
        BigDecimal gst = lease.isGstApplicable() ? Money.percentOf(base, lease.getGstRatePercent()) : BigDecimal.ZERO;
        String description = rentDescription(start, end);

        RentInvoice invoice = RentInvoice.builder()
                .lease(lease)
                .tenantId(lease.getTenant().getId())
                .unitId(lease.getUnit().getId())
                .type(InvoiceType.RENT)
                .periodMonth(month.toString())
                .periodStart(start)
                .periodEnd(end)
                .rentDueTiming(lease.getRentDueTiming())
                .description(description)
                .issueDate(today)
                .dueDate(lease.getRentDueTiming() == RentDueTiming.CYCLE_START ? start : end.plusDays(1))
                .baseAmount(base)
                .gstAmount(Money.nz(gst))
                .build();
        return saveNewInvoice(invoice, lease, today, noNotify);
    }

    static String rentDescription(LocalDate start, LocalDate end) {
        YearMonth startMonth = YearMonth.from(start);
        YearMonth endMonth = YearMonth.from(end);
        long startDays = ChronoUnit.DAYS.between(start, startMonth.equals(endMonth) ? end.plusDays(1) : startMonth.plusMonths(1).atDay(1));
        long endDays = startMonth.equals(endMonth) ? 0 : end.getDayOfMonth();
        YearMonth label = endDays > startDays ? endMonth : startMonth;
        return "Rent for " + label.format(MONTH_LABEL) + " (" + start.format(DATE_LABEL) + " – " + end.format(DATE_LABEL) + ")";
    }

    private BigDecimal scheduledRent(Lease lease, LocalDate start) {
        List<RentChange> changes = rentChanges.findByLeaseIdOrderByEffectiveFromDescIdDesc(lease.getId());
        Collections.reverse(changes);
        BigDecimal rate = changes.isEmpty() || changes.get(0).getOldRent() == null
                ? lease.getMonthlyRent() : changes.get(0).getOldRent();
        for (RentChange change : changes) {
            LocalDate effective = change.getEffectiveFrom();
            if (effective.isAfter(start)) break;
            rate = change.getNewRent();
        }
        return Money.nz(rate);
    }

    /** One-off charge or opening balance. */
    RentInvoice createCharge(Lease lease, String description, BigDecimal base, boolean applyGst, LocalDate due,
                             String notes, LocalDate today) {
        BigDecimal gst = applyGst ? Money.percentOf(base, lease.getGstRatePercent()) : BigDecimal.ZERO;
        RentInvoice invoice = RentInvoice.builder()
                .lease(lease)
                .tenantId(lease.getTenant().getId())
                .unitId(lease.getUnit().getId())
                .type(InvoiceType.CHARGE)
                .description(description)
                .issueDate(today)
                .dueDate(due)
                .baseAmount(Money.nz(base))
                .gstAmount(Money.nz(gst))
                .notes(notes)
                .build();
        return saveNewInvoice(invoice, lease, today, false);
    }

    private RentInvoice saveNewInvoice(RentInvoice invoice, Lease lease, LocalDate today, boolean noNotify) {
        invoice.recalculateTotal();
        invoice = invoices.save(invoice);
        invoice.setInvoiceNumber(number("RI", invoice.getIssueDate().getYear(), invoice.getId()));
        recomputeStatus(invoice, today);
        settleFromAdvances(lease);
        if (!noNotify && properties.notifications().invoiceIssued() && lease.isRemindersEnabled()) {
            notifier.notifyTenant(lease.getTenant(), "RENT_INVOICE_ISSUED", invoiceParams(invoice, lease));
        }

        return invoice;
    }

    void recordHistoricalPayment(Lease lease, List<RentInvoice> historical, PaymentMode mode, LocalDate on, String actor) {
        BigDecimal amount = historical.stream().map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.signum() == 0) return;
        RentPayment payment = newPayment(lease, amount, mode, on, null, "Rent paid before lease entry", actor);
        allocate(payment, historical, today());
    }

    void recordHistoricalPayment(Lease lease, RentInvoice invoice, BigDecimal amount, PaymentMode mode, LocalDate on, String actor) {
        if (amount.compareTo(invoice.balance()) > 0) {
            throw new BadRequestException("Payment for " + invoice.getPeriodMonth() + " exceeds the remaining rent of ₹" + Money.plain(invoice.balance()));
        }
        RentPayment payment = newPayment(lease, amount, mode, on, null, "Rent paid before lease entry", actor);
        allocate(payment, List.of(invoice), today());
    }

    @Transactional
    public InvoiceResponse addCharge(ChargeRequest req) {
        Lease lease = lease(req.leaseId());
        if (lease.getStatus() == LeaseStatus.DRAFT) {
            throw new BadRequestException("Activate the lease before adding charges");
        }
        if (req.applyGst() && !lease.isGstApplicable()) {
            throw new BadRequestException("GST isn't enabled on this lease");
        }
        LocalDate today = today();
        RentInvoice invoice = createCharge(lease, req.description().trim(), req.amount(), req.applyGst(),
                req.dueDate() != null ? req.dueDate() : today, blankToNull(req.notes()), today);
        return detail(invoice);
    }

    // ───────────────────────────────────────────── overdue & late fees

    /** Marks unpaid invoices past due + grace as OVERDUE and adds the late fee once. */
    @Transactional
    public int markOverdue(LocalDate today) {
        int newlyOverdue = 0;
        for (RentInvoice inv : invoices.findUnpaidDueBefore(
                EnumSet.of(InvoiceStatus.DUE, InvoiceStatus.PARTIALLY_PAID, InvoiceStatus.OVERDUE), today)) {
            Lease lease = inv.getLease();
            if (!today.isAfter(inv.getDueDate().plusDays(lease.getGraceDays()))) {
                continue;
            }
            if (!inv.isLateFeeApplied()) {
                // Flag means "late-fee rule evaluated", so it is charged at most once per invoice.
                inv.setLateFeeApplied(true);
                if (inv.getType() == InvoiceType.RENT && lease.getLateFeeType() != LateFeeType.NONE && Money.positive(lease.getLateFeeValue())) {
                    BigDecimal fee = lease.getLateFeeType() == LateFeeType.FLAT
                            ? Money.nz(lease.getLateFeeValue())
                            : Money.rupees(Money.percentOf(inv.balance(), lease.getLateFeeValue()));
                    if (fee.signum() > 0) {
                        inv.setLateFee(inv.getLateFee().add(fee));
                        inv.recalculateTotal();
                        inv.setNotes(appendNote(inv.getNotes(), "Late fee ₹" + fee.toPlainString() + " added on " + today.format(DAY_LABEL)));
                    }
                }
            }
            if (inv.getStatus() != InvoiceStatus.OVERDUE) {
                inv.setStatus(InvoiceStatus.OVERDUE);
                newlyOverdue++;
            }
        }
        return newlyOverdue;
    }

    void recomputeStatus(RentInvoice inv, LocalDate today) {
        if (inv.getStatus() == InvoiceStatus.CANCELLED) {
            return;
        }
        if (inv.balance().signum() <= 0) {
            inv.setStatus(InvoiceStatus.PAID);
        } else if (today.isAfter(inv.getDueDate().plusDays(inv.getLease().getGraceDays()))) {
            inv.setStatus(InvoiceStatus.OVERDUE);
        } else if (inv.getPaidAmount().signum() > 0) {
            inv.setStatus(InvoiceStatus.PARTIALLY_PAID);
        } else {
            inv.setStatus(InvoiceStatus.DUE);
        }
    }

    // ───────────────────────────────────────────── invoice queries & corrections

    @Transactional(readOnly = true)
    public PagedResponse<InvoiceResponse> searchInvoices(InvoiceStatus status, boolean openOnly, Long leaseId, Long tenantId,
                                                        Long propertyId, String month, int page, int size) {
        LocalDate today = today();
        return RentalMapper.paged(invoices.search(status, openOnly, leaseId, tenantId, propertyId, blankToNull(month), PageRequest.of(page, size)),
                i -> RentalMapper.invoice(i, today, null));
    }

    @Transactional(readOnly = true)
    public InvoiceResponse getInvoice(Long id) {
        return detail(invoice(id));
    }

    @Transactional
    public InvoiceResponse waive(Long id, BigDecimal amount, String reason) {
        RentInvoice inv = invoice(id);
        if (!inv.isOpen()) {
            throw new BadRequestException("Only an unpaid invoice can be waived");
        }
        BigDecimal value = Money.nz(amount);
        if (value.compareTo(inv.balance()) > 0) {
            throw new BadRequestException("You can waive at most ₹" + inv.balance().toPlainString());
        }
        inv.setWaivedAmount(inv.getWaivedAmount().add(value));
        inv.recalculateTotal();
        inv.setNotes(appendNote(inv.getNotes(), "Waived ₹" + value.toPlainString() + " on " + today().format(DAY_LABEL) + ": " + reason.trim()));
        recomputeStatus(inv, today());
        return detail(inv);
    }

    @Transactional
    public InvoiceResponse cancel(Long id, String reason) {
        RentInvoice inv = invoice(id);
        if (inv.getStatus() == InvoiceStatus.CANCELLED) {
            throw new BadRequestException("Invoice is already cancelled");
        }
        if (inv.getPaidAmount().signum() > 0) {
            throw new BadRequestException("This invoice has payments against it. Void those payments first, or waive the balance.");
        }
        cancelInvoice(inv, reason.trim());
        return detail(inv);
    }

    /**
     * A cancelled invoice gives up its month key, so that month can be raised again
     * with the lease's current terms (by the billing job for the current cycle, or
     * "Raise invoices" for an earlier one). To forgive rent, waive it instead.
     */
    void cancelInvoice(RentInvoice inv, String reason) {
        inv.setStatus(InvoiceStatus.CANCELLED);
        inv.setPeriodMonth(null);
        inv.setNotes(appendNote(inv.getNotes(), "Cancelled on " + today().format(DAY_LABEL) + ": " + reason));
    }

    /** Cancel unstarted unpaid cycles; shorten the final cycle on actual move-out, preserving advance due dates. */
    void cancelRentAfter(Lease lease, LocalDate lastDay, String reason, boolean movedOut) {
        for (RentInvoice inv : invoices.findRentEndingAfter(lease.getId(), lastDay)) {
            if (inv.getPeriodStart().isAfter(lastDay) && inv.getPaidAmount().signum() == 0) {
                cancelInvoice(inv, reason);
            } else if (movedOut && !inv.getPeriodStart().isAfter(lastDay)
                    && (inv.getDueDate().equals(inv.getPeriodEnd()) || inv.getDueDate().equals(inv.getPeriodEnd().plusDays(1))
                    || (inv.getRentDueTiming() == RentDueTiming.CYCLE_START && inv.getDueDate().equals(inv.getPeriodStart())))) {
                boolean dueAtEnd = (inv.getDueDate().equals(inv.getPeriodEnd()) || inv.getDueDate().equals(inv.getPeriodEnd().plusDays(1)))
                        && inv.getRentDueTiming() != RentDueTiming.CYCLE_START;
                boolean dueAfterEnd = inv.getDueDate().equals(inv.getPeriodEnd().plusDays(1));
                inv.setPeriodEnd(lastDay);
                if (dueAtEnd) inv.setDueDate(dueAfterEnd ? lastDay.plusDays(1) : lastDay);
                inv.setDescription(rentDescription(inv.getPeriodStart(), lastDay));
                String note = reason + "; full cycle rent remains payable";
                String existing = inv.getNotes();
                String combined = existing == null || existing.isBlank() ? note : existing + "\n" + note;
                if (combined.length() <= 500) inv.setNotes(combined);
                else log.warn("Could not append move-out note to invoice {} because its notes are full", inv.getId());
                recomputeStatus(inv, today());
            }
        }
    }

    @Transactional(readOnly = true)
    public LeaseStatement statement(Long leaseId) {
        Lease lease = lease(leaseId);
        List<Long> chain = ledger.chainIds(lease);
        record Row(LocalDate date, int order, StatementEntry entry) {
        }
        List<Row> rows = new ArrayList<>();
        BigDecimal billed = BigDecimal.ZERO;
        BigDecimal paid = BigDecimal.ZERO;
        for (Long id : chain) {
            for (RentInvoice i : invoices.findByLeaseIdOrderByIssueDateAscIdAsc(id)) {
                if (i.getStatus() == InvoiceStatus.CANCELLED) continue;
                billed = billed.add(i.getTotalAmount());
                rows.add(new Row(i.getIssueDate(), 0, new StatementEntry(i.getIssueDate(), "INVOICE", i.getId(), i.getInvoiceNumber(),
                        RentalMapper.description(i), i.getTotalAmount(), null, null)));
            }
            for (RentPayment p : payments.findByLeaseIdAndVoidedFalseOrderByReceivedOnAscIdAsc(id)) {
                paid = paid.add(p.getAmount());
                String desc = "Payment · " + p.getMode().name().replace('_', ' ').toLowerCase()
                        + (p.getReference() != null ? " · " + p.getReference() : "");
                rows.add(new Row(p.getReceivedOn(), 1, new StatementEntry(p.getReceivedOn(), "PAYMENT", p.getId(), p.getReceiptNumber(),
                        desc, null, p.getAmount(), null)));
            }
        }
        rows.sort(Comparator.comparing(Row::date).thenComparingInt(Row::order));
        BigDecimal running = BigDecimal.ZERO;
        List<StatementEntry> entries = new ArrayList<>();
        for (Row r : rows) {
            StatementEntry e = r.entry();
            running = running.add(Money.nz(e.debit())).subtract(Money.nz(e.credit()));
            entries.add(new StatementEntry(e.date(), e.kind(), e.refId(), e.reference(), e.description(), e.debit(), e.credit(), Money.nz(running)));
        }
        return new LeaseStatement(lease.getId(), lease.getLeaseNumber(), lease.getTenant().getName(),
                Money.nz(billed), Money.nz(paid), Money.nz(running), entries);
    }

    // ───────────────────────────────────────────── payments

    @Transactional
    public PaymentResponse recordPayment(PaymentRequest req, String actor) {
        Lease lease = lease(req.leaseId());
        if (lease.getStatus() == LeaseStatus.DRAFT) {
            throw new BadRequestException("Activate the lease before recording rent");
        }
        if (req.mode() == PaymentMode.DEPOSIT_ADJUSTMENT) {
            throw new BadRequestException("To pay dues from the security deposit, use the lease's deposit section");
        }
        LocalDate today = today();
        LocalDate on = req.receivedOn() != null ? req.receivedOn() : today;
        if (on.isAfter(today)) {
            throw new BadRequestException("Payment date can't be in the future");
        }
        List<RentInvoice> open = invoices.findOpenByLeases(ledger.chainIds(lease));
        if (req.invoiceId() != null) {
            RentInvoice target = open.stream().filter(i -> i.getId().equals(req.invoiceId())).findFirst()
                    .orElseThrow(() -> new BadRequestException("That invoice isn't open on this lease"));
            open = new ArrayList<>(open);
            open.remove(target);
            open.add(0, target);
        }
        RentPayment payment = newPayment(lease, req.amount(), req.mode(), on, blankToNull(req.reference()), blankToNull(req.note()), actor);
        allocate(payment, open, today);

        Map<String, String> params = new HashMap<>();
        params.put("receiptNumber", payment.getReceiptNumber());
        params.put("amount", Money.plain(payment.getAmount()));
        params.put("mode", payment.getMode().name().replace('_', ' '));
        params.put("receivedOn", on.format(DAY_LABEL));
        params.put("unitLabel", unitLabel(lease));
        params.put("balance", Money.plain(open.stream().map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add)));
        if (lease.isRemindersEnabled()) {
            notifier.notifyTenant(lease.getTenant(), "RENT_PAYMENT_RECEIVED", params);
        }
        return paymentDetail(payment);
    }

    /** Used when part of the security deposit is applied to dues. */
    RentPayment payFromDeposit(Lease lease, BigDecimal amount, LocalDate on, String note, String actor) {
        List<RentInvoice> open = invoices.findOpenByLeases(ledger.chainIds(lease));
        BigDecimal due = open.stream().map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount.compareTo(due) > 0) {
            throw new BadRequestException("Only ₹" + Money.plain(due) + " is due on this lease");
        }
        RentPayment payment = newPayment(lease, amount, PaymentMode.DEPOSIT_ADJUSTMENT, on, null, note, actor);
        allocate(payment, open, today());
        return payment;
    }

    private RentPayment newPayment(Lease lease, BigDecimal amount, PaymentMode mode, LocalDate on, String reference,
                                   String note, String actor) {
        RentPayment payment = payments.save(RentPayment.builder()
                .lease(lease)
                .tenantId(lease.getTenant().getId())
                .amount(Money.nz(amount))
                .mode(mode)
                .receivedOn(on)
                .reference(reference)
                .note(note)
                .recordedBy(actor)
                .build());
        payment.setReceiptNumber(number("RR", on.getYear(), payment.getId()));
        return payment;
    }

    @Transactional
    public PaymentResponse voidPayment(Long id, String reason) {
        RentPayment p = payment(id);
        if (p.isVoided()) {
            throw new BadRequestException("Payment is already voided");
        }
        LocalDate today = today();
        List<PaymentAllocation> list = allocations.findByPaymentId(id);
        for (PaymentAllocation a : list) {
            RentInvoice inv = a.getInvoice();
            inv.setPaidAmount(inv.getPaidAmount().subtract(a.getAmount()));
            recomputeStatus(inv, today);
        }
        allocations.deleteAll(list);
        p.setAllocatedAmount(BigDecimal.ZERO);
        p.setVoided(true);
        p.setVoidReason(reason.trim());
        p.setVoidedAt(java.time.LocalDateTime.now(clock));
        if (p.getMode() == PaymentMode.DEPOSIT_ADJUSTMENT) {
            // The deposit was never really used: put it back.
            deposits.findByPaymentId(id).ifPresent(deposits::delete);
        }
        // Reopened invoices may be covered by other advances on the account.
        settleFromAdvances(p.getLease());
        return paymentDetail(p);
    }

    @Transactional(readOnly = true)
    public PagedResponse<PaymentResponse> searchPayments(Long leaseId, Long tenantId, LocalDate from, LocalDate to,
                                                         boolean includeVoided, int page, int size) {
        return RentalMapper.paged(payments.search(leaseId, tenantId, from, to, includeVoided, PageRequest.of(page, size)),
                p -> RentalMapper.payment(p, null));
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long id) {
        return paymentDetail(payment(id));
    }

    // ───────────────────────────────────────────── allocation

    /** Uses any advances on the lease account to settle its open invoices. */
    void settleFromAdvances(Lease lease) {
        List<Long> chain = ledger.chainIds(lease);
        List<RentPayment> advances = payments.findWithUnallocated(chain);
        if (advances.isEmpty()) {
            return;
        }
        List<RentInvoice> open = invoices.findOpenByLeases(chain);
        LocalDate today = today();
        for (RentPayment p : advances) {
            allocate(p, open, today);
        }
    }

    private void allocate(RentPayment payment, List<RentInvoice> open, LocalDate today) {
        BigDecimal remaining = payment.unallocated();
        for (RentInvoice inv : open) {
            if (remaining.signum() <= 0) break;
            BigDecimal balance = inv.balance();
            if (balance.signum() <= 0) continue;
            BigDecimal amount = Money.min(remaining, balance);
            allocations.save(PaymentAllocation.builder().payment(payment).invoice(inv).amount(amount).build());
            inv.setPaidAmount(inv.getPaidAmount().add(amount));
            recomputeStatus(inv, today);
            payment.setAllocatedAmount(payment.getAllocatedAmount().add(amount));
            remaining = remaining.subtract(amount);
        }
    }

    // ───────────────────────────────────────────── helpers

    InvoiceResponse detail(RentInvoice inv) {
        List<AllocationLine> lines = allocations.findByInvoiceId(inv.getId()).stream().map(RentalMapper::allocation).toList();
        return RentalMapper.invoice(inv, today(), lines);
    }

    private PaymentResponse paymentDetail(RentPayment p) {
        List<AllocationLine> lines = allocations.findByPaymentId(p.getId()).stream().map(RentalMapper::allocation).toList();
        return RentalMapper.payment(p, lines);
    }

    Map<String, String> invoiceParams(RentInvoice inv, Lease lease) {
        Map<String, String> params = new HashMap<>();
        params.put("invoiceNumber", inv.getInvoiceNumber());
        params.put("description", inv.getDescription());
        params.put("amount", Money.plain(inv.getTotalAmount()));
        params.put("balance", Money.plain(inv.balance()));
        params.put("dueDate", inv.getDueDate().format(DAY_LABEL));
        params.put("unitLabel", unitLabel(lease));
        return params;
    }

    static String unitLabel(Lease lease) {
        return lease.getUnit().getUnitType().name().charAt(0) + lease.getUnit().getUnitType().name().substring(1).toLowerCase()
                + " " + lease.getUnit().getUnitNumber() + ", " + lease.getUnit().getProperty().getName();
    }

    static String number(String prefix, int year, Long id) {
        return String.format("%s-%d-%06d", prefix, year, id);
    }

    static String appendNote(String existing, String line) {
        String joined = existing == null || existing.isBlank() ? line : existing + "\n" + line;
        return joined.length() > 500 ? joined.substring(joined.length() - 500) : joined;
    }

    private Lease lease(Long id) {
        return leases.findById(id).orElseThrow(() -> new ResourceNotFoundException("Lease", "id", id));
    }

    private RentInvoice invoice(Long id) {
        return invoices.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", id));
    }

    private RentPayment payment(Long id) {
        return payments.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payment", "id", id));
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }
}
