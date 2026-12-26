package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.rental.dto.ReportResponses.*;
import com.devanshelectricals.rental.entity.*;
import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.enums.LeaseStatus;
import com.devanshelectricals.rental.enums.PaymentMode;
import com.devanshelectricals.rental.enums.UnitStatus;
import com.devanshelectricals.rental.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.devanshelectricals.rental.service.PropertyService.RUNNING;

/**
 * Owner dashboard and reports. Rental portfolios here are tens to a few
 * hundred units, so figures are aggregated in memory from a handful of
 * queries rather than with report-specific SQL.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReportService {

    private final RentalUnitRepository units;
    private final LeaseRepository leases;
    private final RentInvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final DepositTransactionRepository deposits;
    private final Clock clock;

    public Dashboard dashboard() {
        LocalDate today = LocalDate.now(clock);
        YearMonth month = YearMonth.from(today);

        List<RentalUnit> activeUnits = units.findAllWithProperty().stream().filter(RentalUnit::isActive)
                .filter(u -> u.getStatus() != UnitStatus.OWNER_OCCUPIED).toList();
        Map<UnitStatus, Long> byStatus = activeUnits.stream().collect(Collectors.groupingBy(RentalUnit::getStatus, Collectors.counting()));
        long occupied = byStatus.getOrDefault(UnitStatus.OCCUPIED, 0L);
        long notice = byStatus.getOrDefault(UnitStatus.NOTICE_PERIOD, 0L);
        long total = activeUnits.size();
        BigDecimal occupancy = total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf((occupied + notice) * 100).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);

        List<Lease> running = leases.findByStatusIn(RUNNING);
        BigDecimal rentRoll = running.stream().map(Lease::getMonthlyRent).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal billed = invoices.findIssuedBetween(month.atDay(1), month.atEndOfMonth()).stream()
                .map(RentInvoice::getTotalAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal collected = payments.findReceivedBetween(month.atDay(1), month.atEndOfMonth()).stream()
                .filter(p -> p.getMode() != PaymentMode.DEPOSIT_ADJUSTMENT)
                .map(RentPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);

        List<RentInvoice> open = invoices.findAllOpen();
        BigDecimal outstanding = open.stream().map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<RentInvoice> overdueList = open.stream().filter(i -> i.getStatus() == InvoiceStatus.OVERDUE).toList();
        BigDecimal overdue = overdueList.stream().map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add);

        BigDecimal advances = payments.findAllWithUnallocated().stream().map(RentPayment::unallocated).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal depositsHeld = deposits.findAllByOrderByTxnDateAscIdAsc().stream().map(DepositTransaction::signedAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        List<LeaseAlert> expiring = running.stream()
                .filter(l -> l.getRenewedToLeaseId() == null && !l.getEndDate().isBefore(today) && !l.getEndDate().isAfter(today.plusDays(60)))
                .sorted(Comparator.comparing(Lease::getEndDate))
                .map(l -> alert(l, ChronoUnit.DAYS.between(today, l.getEndDate()))).toList();
        List<LeaseAlert> ended = running.stream().filter(l -> l.getEndDate().isBefore(today))
                .sorted(Comparator.comparing(Lease::getEndDate))
                .map(l -> alert(l, ChronoUnit.DAYS.between(l.getEndDate(), today))).toList();

        List<DueRow> topDues = dueRows(open, today).stream().limit(5).toList();
        List<UpcomingDue> dueThisWeek = open.stream()
                .filter(i -> i.getStatus() != InvoiceStatus.OVERDUE && !i.getDueDate().isBefore(today) && !i.getDueDate().isAfter(today.plusDays(7)))
                .sorted(Comparator.comparing(RentInvoice::getDueDate))
                .map(i -> new UpcomingDue(i.getId(), i.getInvoiceNumber(), i.getLease().getId(), i.getLease().getTenant().getName(),
                        i.getLease().getUnit().getUnitNumber(), i.getDueDate(), i.balance()))
                .toList();

        return new Dashboard(today, total, occupied, notice, byStatus.getOrDefault(UnitStatus.VACANT, 0L),
                byStatus.getOrDefault(UnitStatus.MAINTENANCE, 0L), occupancy, Money.nz(rentRoll), Money.nz(billed), Money.nz(collected),
                Money.nz(outstanding), Money.nz(overdue), overdueList.size(), Money.nz(advances), Money.nz(depositsHeld),
                expiring, ended, topDues, dueThisWeek);
    }

    public OutstandingReport outstanding() {
        LocalDate today = LocalDate.now(clock);
        List<DueRow> rows = dueRows(invoices.findAllOpen(), today);
        return new OutstandingReport(today,
                total(rows, DueRow::outstanding), total(rows, DueRow::notYetDue), total(rows, DueRow::days0to30),
                total(rows, DueRow::days31to60), total(rows, DueRow::days61to90), total(rows, DueRow::over90), rows);
    }

    public CollectionReport collections(LocalDate from, LocalDate to) {
        checkRange(from, to);
        List<RentPayment> list = payments.findReceivedBetween(from, to);
        Map<String, BigDecimal> byMode = new LinkedHashMap<>();
        for (PaymentMode mode : PaymentMode.values()) {
            BigDecimal sum = list.stream().filter(p -> p.getMode() == mode).map(RentPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (sum.signum() > 0) byMode.put(mode.name(), Money.nz(sum));
        }
        List<RentPayment> realMoney = list.stream().filter(p -> p.getMode() != PaymentMode.DEPOSIT_ADJUSTMENT).toList();
        return new CollectionReport(from, to,
                Money.nz(realMoney.stream().map(RentPayment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add)),
                realMoney.size(), byMode,
                periodRows(realMoney, p -> YearMonth.from(p.getReceivedOn()).toString(), true),
                periodRows(realMoney, p -> p.getLease().getUnit().getProperty().getName(), false));
    }

    public UnitIncomeReport unitIncome(LocalDate from, LocalDate to) {
        checkRange(from, to);
        Map<Long, BigDecimal> billed = invoices.findIssuedBetween(from, to).stream()
                .collect(Collectors.groupingBy(RentInvoice::getUnitId, Collectors.reducing(BigDecimal.ZERO, RentInvoice::getTotalAmount, BigDecimal::add)));
        Map<Long, BigDecimal> collected = payments.findReceivedBetween(from, to).stream()
                .filter(p -> p.getMode() != PaymentMode.DEPOSIT_ADJUSTMENT)
                .collect(Collectors.groupingBy(p -> p.getLease().getUnit().getId(), Collectors.reducing(BigDecimal.ZERO, RentPayment::getAmount, BigDecimal::add)));
        Map<Long, BigDecimal> due = invoices.findAllOpen().stream()
                .collect(Collectors.groupingBy(RentInvoice::getUnitId, Collectors.reducing(BigDecimal.ZERO, RentInvoice::balance, BigDecimal::add)));
        Map<Long, String> currentTenant = leases.findByStatusIn(RUNNING).stream()
                .collect(Collectors.toMap(l -> l.getUnit().getId(), l -> l.getTenant().getName(), (a, b) -> a));

        List<UnitIncomeRow> rows = units.findAllWithProperty().stream()
                .filter(u -> u.isActive() || billed.containsKey(u.getId()) || collected.containsKey(u.getId()))
                .map(u -> new UnitIncomeRow(u.getId(), u.getUnitNumber(), u.getProperty().getName(), u.getStatus().name(),
                        currentTenant.get(u.getId()),
                        Money.nz(billed.getOrDefault(u.getId(), BigDecimal.ZERO)),
                        Money.nz(collected.getOrDefault(u.getId(), BigDecimal.ZERO)),
                        Money.nz(due.getOrDefault(u.getId(), BigDecimal.ZERO))))
                .toList();
        return new UnitIncomeReport(from, to, total(rows, UnitIncomeRow::billed), total(rows, UnitIncomeRow::collected),
                total(rows, UnitIncomeRow::outstanding), rows);
    }

    public DepositReport depositReport() {
        Map<Long, List<DepositTransaction>> byLease = deposits.findAllByOrderByTxnDateAscIdAsc().stream()
                .collect(Collectors.groupingBy(d -> d.getLease().getId()));
        List<DepositRow> rows = new ArrayList<>();
        for (Lease l : leases.findAllWithDetails()) {
            if (l.getStatus() == LeaseStatus.DRAFT) continue;
            List<DepositTransaction> txns = byLease.getOrDefault(l.getId(), List.of());
            if (txns.isEmpty() && l.getSecurityDeposit().signum() == 0) continue;
            BigDecimal received = sum(txns, t -> t.isInflow() ? t.getAmount() : BigDecimal.ZERO);
            BigDecimal held = sum(txns, DepositTransaction::signedAmount);
            BigDecimal refunded = sum(txns, t -> t.getType() == com.devanshelectricals.rental.enums.DepositTxnType.REFUNDED ? t.getAmount() : BigDecimal.ZERO);
            BigDecimal used = sum(txns, t -> switch (t.getType()) {
                case DEDUCTION, FORFEITED, ADJUSTED_TO_RENT -> t.getAmount();
                default -> BigDecimal.ZERO;
            });
            BigDecimal pending = l.isRunning() ? l.getSecurityDeposit().subtract(received).max(BigDecimal.ZERO) : BigDecimal.ZERO;
            if (l.getStatus() == LeaseStatus.RENEWED && held.signum() == 0) continue; // moved to the renewal
            rows.add(new DepositRow(l.getId(), l.getLeaseNumber(), l.getStatus().name(), l.getTenant().getName(),
                    l.getUnit().getUnitNumber(), l.getUnit().getProperty().getName(), l.getSecurityDeposit(),
                    Money.nz(held), Money.nz(pending), Money.nz(refunded), Money.nz(used)));
        }
        rows.sort(Comparator.comparing(DepositRow::held).reversed());
        return new DepositReport(
                total(rows.stream().filter(r -> !"EXPIRED".equals(r.leaseStatus()) && !"TERMINATED".equals(r.leaseStatus())).toList(), DepositRow::agreed),
                total(rows, DepositRow::held), total(rows, DepositRow::pendingToCollect), total(rows, DepositRow::refunded), rows);
    }

    // ───────────────────────────────────────────── helpers

    /** Arrears per lease with ageing buckets by days past the due date, largest first. */
    private List<DueRow> dueRows(List<RentInvoice> open, LocalDate today) {
        Map<Long, List<RentInvoice>> byLease = open.stream().collect(Collectors.groupingBy(i -> i.getLease().getId()));
        Map<Long, LocalDate> lastPayment = new HashMap<>();
        for (Long leaseId : byLease.keySet()) {
            List<RentPayment> list = payments.findByLeaseIdAndVoidedFalseOrderByReceivedOnAscIdAsc(leaseId);
            if (!list.isEmpty()) lastPayment.put(leaseId, list.get(list.size() - 1).getReceivedOn());
        }
        List<DueRow> rows = new ArrayList<>();
        byLease.forEach((leaseId, list) -> {
            Lease l = list.get(0).getLease();
            BigDecimal[] b = {BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO};
            LocalDate oldest = null;
            for (RentInvoice i : list) {
                long late = ChronoUnit.DAYS.between(i.getDueDate(), today);
                int bucket = late <= 0 ? 0 : late <= 30 ? 1 : late <= 60 ? 2 : late <= 90 ? 3 : 4;
                b[bucket] = b[bucket].add(i.balance());
                if (oldest == null || i.getDueDate().isBefore(oldest)) oldest = i.getDueDate();
            }
            BigDecimal totalDue = Arrays.stream(b).reduce(BigDecimal.ZERO, BigDecimal::add);
            rows.add(new DueRow(l.getId(), l.getLeaseNumber(), l.getStatus().name(), l.getTenant().getId(), l.getTenant().getName(),
                    l.getTenant().getPhone(), l.getUnit().getUnitNumber(), l.getUnit().getProperty().getName(), Money.nz(totalDue),
                    Money.nz(b[0]), Money.nz(b[1]), Money.nz(b[2]), Money.nz(b[3]), Money.nz(b[4]), oldest, lastPayment.get(leaseId), list.size()));
        });
        rows.sort(Comparator.comparing(DueRow::outstanding).reversed());
        return rows;
    }

    private static List<CollectionPeriodRow> periodRows(List<RentPayment> list, Function<RentPayment, String> key, boolean sortByKey) {
        Map<String, List<RentPayment>> grouped = list.stream().collect(Collectors.groupingBy(key));
        List<CollectionPeriodRow> rows = grouped.entrySet().stream()
                .map(e -> new CollectionPeriodRow(e.getKey(), Money.nz(sum(e.getValue(), RentPayment::getAmount)), e.getValue().size()))
                .collect(Collectors.toCollection(ArrayList::new));
        rows.sort(sortByKey ? Comparator.comparing(CollectionPeriodRow::period) : Comparator.comparing(CollectionPeriodRow::amount).reversed());
        return rows;
    }

    private static <T> BigDecimal sum(List<T> list, Function<T, BigDecimal> f) {
        return list.stream().map(f).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static <T> BigDecimal total(List<T> rows, Function<T, BigDecimal> f) {
        return Money.nz(sum(rows, f));
    }

    private static LeaseAlert alert(Lease l, long days) {
        return new LeaseAlert(l.getId(), l.getLeaseNumber(), l.getTenant().getName(), l.getUnit().getUnitNumber(),
                l.getUnit().getProperty().getName(), l.getEndDate(), days, l.getMonthlyRent());
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) throw new BadRequestException("'From' date must be on or before 'to' date");
        if (ChronoUnit.DAYS.between(from, to) > 3660) throw new BadRequestException("Choose a range of at most 10 years");
    }
}
