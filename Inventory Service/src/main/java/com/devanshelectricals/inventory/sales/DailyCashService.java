package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.inventory.entity.*;
import com.devanshelectricals.inventory.enums.AccountEntryType;
import com.devanshelectricals.inventory.enums.PaymentMode;
import com.devanshelectricals.inventory.enums.RefundMode;
import com.devanshelectricals.inventory.repository.*;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class DailyCashService {
    private static final Set<String> PAYMENT_MODES = Set.of("CASH", "UPI", "CARD", "BANK_TRANSFER");
    private final CashDayRepository days;
    private final CashMovementRepository movements;
    private final OfflineSaleRepository bills;
    private final AccountEntryRepository accounts;
    private final SaleReturnRepository returns;
    private final SalesReportService reports;

    public record DayInput(@NotNull @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal openingCash,
                           @PositiveOrZero @Digits(integer = 12, fraction = 2) BigDecimal countedCash,
                           @Size(max = 1000) String note, Long version) {}
    public record MovementInput(@NotNull CashMovement.Direction direction,
                                @NotNull @Positive @Digits(integer = 12, fraction = 2) BigDecimal amount,
                                @NotBlank @Size(max = 255) String reason) {}
    public record VoidInput(@NotBlank @Size(max = 255) String reason) {}
    public record DayView(BigDecimal openingCash, BigDecimal countedCash, String note, Long version) {}
    public record MovementView(Long id, String direction, BigDecimal amount, String reason, LocalDateTime createdAt,
                               LocalDateTime voidedAt, String voidReason) {}
    public record Summary(LocalDate date, BigDecimal onlineSales, BigDecimal counterSales, BigDecimal creditBilled,
                          Map<String, BigDecimal> counterReceipts, Map<String, BigDecimal> accountReceipts,
                          Map<String, BigDecimal> refunds, BigDecimal supplierCashPaid,
                          int unknownPaymentCount, DayView day, BigDecimal suggestedOpening,
                          BigDecimal manualCashIn, BigDecimal manualCashOut, BigDecimal expectedCash,
                          BigDecimal difference, List<MovementView> movements) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(LocalDate date) {
        requireDate(date);
        var saleTotals = reports.summary(date, date);
        Map<String, BigDecimal> counter = new TreeMap<>();
        Map<String, BigDecimal> accountReceipts = new TreeMap<>();
        Map<String, BigDecimal> refunds = new TreeMap<>();
        BigDecimal credit = BigDecimal.ZERO;
        int unknown = 0;
        for (OfflineSale bill : bills.findBySaleDate(date)) {
            if (bill.getAmountPaid() == null) {
                unknown++;
                continue;
            }
            if (bill.getPaymentMode() == PaymentMode.CREDIT) {
                credit = credit.add(bill.getTotalAmount().subtract(bill.getAmountPaid()));
            }
            String mode = bill.getPaymentMode() == PaymentMode.CREDIT ? "CASH" : bill.getPaymentMode().name();
            add(counter, mode, bill.getAmountPaid());
        }
        BigDecimal supplierCash = BigDecimal.ZERO;
        for (AccountEntry entry : accounts.findByEntryDateAndTypeIn(date,
                EnumSet.of(AccountEntryType.PAYMENT_RECEIVED, AccountEntryType.PAYMENT_MADE))) {
            if (entry.getType() == AccountEntryType.PAYMENT_RECEIVED && "BILL".equals(entry.getReferenceType())) continue;
            if (entry.getPaymentMode() == null || !PAYMENT_MODES.contains(entry.getPaymentMode())) {
                unknown++;
                continue;
            }
            BigDecimal paid = entry.getAmount().negate();
            if (entry.getType() == AccountEntryType.PAYMENT_RECEIVED) add(accountReceipts, entry.getPaymentMode(), paid);
            else if ("CASH".equals(entry.getPaymentMode())) supplierCash = supplierCash.add(paid);
        }
        for (SaleReturn ret : returns.findByReturnDate(date)) {
            if (ret.getRefundMode() != RefundMode.ACCOUNT) add(refunds, ret.getRefundMode().name(), ret.getTotalAmount());
        }
        List<CashMovement> recorded = movements.findByBusinessDateOrderByIdDesc(date);
        BigDecimal manualIn = movementTotal(recorded, CashMovement.Direction.IN);
        BigDecimal manualOut = movementTotal(recorded, CashMovement.Direction.OUT);
        CashDay day = days.findByBusinessDate(date).orElse(null);
        BigDecimal suggested = days.findByBusinessDate(date.minusDays(1)).map(CashDay::getCountedCash).orElse(null);
        BigDecimal expected = day == null || unknown > 0 ? null : day.getOpeningCash()
                .add(counter.getOrDefault("CASH", BigDecimal.ZERO))
                .add(accountReceipts.getOrDefault("CASH", BigDecimal.ZERO))
                .subtract(refunds.getOrDefault("CASH", BigDecimal.ZERO))
                .subtract(supplierCash).add(manualIn).subtract(manualOut);
        BigDecimal difference = expected == null || day.getCountedCash() == null ? null : day.getCountedCash().subtract(expected);
        return new Summary(date, saleTotals.online().revenue(), saleTotals.offline().revenue(), credit,
                counter, accountReceipts, refunds, supplierCash, unknown, day == null ? null : view(day), suggested,
                manualIn, manualOut, expected, difference, recorded.stream().map(DailyCashService::view).toList());
    }

    @Transactional
    public DayView saveDay(LocalDate date, DayInput input, Long userId) {
        requireDate(date);
        CashDay day = days.findByBusinessDate(date).orElse(null);
        if (day == null) {
            if (input.version() != null) throw new ConflictException("Cash day no longer exists; refresh and try again");
            day = CashDay.builder().businessDate(date).build();
        } else if (!Objects.equals(day.getVersion(), input.version())) {
            throw new ConflictException("Cash day changed; refresh and try again");
        }
        day.setOpeningCash(input.openingCash());
        day.setCountedCash(input.countedCash());
        day.setNote(input.note() == null ? null : input.note().trim());
        day.setUpdatedBy(userId);
        return view(days.saveAndFlush(day));
    }

    @Transactional
    public MovementView addMovement(LocalDate date, MovementInput input, Long userId) {
        requireDate(date);
        if (days.findByBusinessDate(date).isEmpty()) throw new BadRequestException("Save opening cash first");
        return view(movements.save(CashMovement.builder().businessDate(date).direction(input.direction())
                .amount(input.amount()).reason(input.reason().trim()).createdBy(userId).build()));
    }

    @Transactional
    public void voidMovement(LocalDate date, Long id, VoidInput input, Long userId) {
        requireDate(date);
        CashMovement movement = movements.findById(id).orElseThrow(() -> new ResourceNotFoundException("Cash movement", "id", id));
        if (!movement.getBusinessDate().equals(date)) throw new BadRequestException("Cash movement does not belong to this day");
        if (movement.getVoidedAt() != null) throw new ConflictException("Cash movement was already voided");
        movement.setVoidedAt(LocalDateTime.now(BusinessClock.ZONE));
        movement.setVoidedBy(userId);
        movement.setVoidReason(input.reason().trim());
    }

    private static void requireDate(LocalDate date) {
        if (date == null || date.isAfter(BusinessClock.today())) throw new BadRequestException("Choose today or an earlier date");
    }

    private static void add(Map<String, BigDecimal> map, String mode, BigDecimal amount) {
        map.merge(mode, amount, BigDecimal::add);
    }

    private static BigDecimal movementTotal(List<CashMovement> rows, CashMovement.Direction direction) {
        return rows.stream().filter(m -> m.getVoidedAt() == null && m.getDirection() == direction)
                .map(CashMovement::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static DayView view(CashDay day) {
        return new DayView(day.getOpeningCash(), day.getCountedCash(), day.getNote(), day.getVersion());
    }

    private static MovementView view(CashMovement m) {
        return new MovementView(m.getId(), m.getDirection().name(), m.getAmount(), m.getReason(), m.getCreatedAt(), m.getVoidedAt(), m.getVoidReason());
    }
}
