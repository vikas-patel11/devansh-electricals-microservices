package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.inventory.dto.response.SalesDtos.ChannelTotals;
import com.devanshelectricals.inventory.dto.response.SalesDtos.SalesSummary;
import com.devanshelectricals.inventory.entity.*;
import com.devanshelectricals.inventory.enums.*;
import com.devanshelectricals.inventory.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DailyCashServiceTest {
    private final CashDayRepository days = mock(CashDayRepository.class);
    private final CashMovementRepository movements = mock(CashMovementRepository.class);
    private final OfflineSaleRepository bills = mock(OfflineSaleRepository.class);
    private final AccountEntryRepository accounts = mock(AccountEntryRepository.class);
    private final SaleReturnRepository returns = mock(SaleReturnRepository.class);
    private final SalesReportService reports = mock(SalesReportService.class);
    private final DailyCashService service = new DailyCashService(days, movements, bills, accounts, returns, reports);
    private final LocalDate date = BusinessClock.today().minusDays(1);

    @BeforeEach
    void setUp() {
        ChannelTotals channel = new ChannelTotals(0, bd("0"), bd("0"), bd("0"), bd("0"), bd("0"), bd("0"), 0);
        when(reports.summary(date, date)).thenReturn(new SalesSummary(date, date, channel, channel, channel, bd("0"), 0, 0));
    }

    @Test
    void combinesCashFlowsWithoutDoubleCountingBillAccountPayment() {
        when(days.findByBusinessDate(date)).thenReturn(Optional.of(CashDay.builder().openingCash(bd("100")).countedCash(bd("500")).version(2L).build()));
        when(days.findByBusinessDate(date.minusDays(1))).thenReturn(Optional.of(CashDay.builder().countedCash(bd("75")).build()));
        when(bills.findBySaleDate(date)).thenReturn(List.of(
                OfflineSale.builder().paymentMode(PaymentMode.CASH).totalAmount(bd("80")).amountPaid(bd("80")).build(),
                OfflineSale.builder().paymentMode(PaymentMode.CREDIT).totalAmount(bd("1000")).amountPaid(bd("300")).build(),
                OfflineSale.builder().paymentMode(PaymentMode.UPI).totalAmount(bd("200")).amountPaid(bd("200")).build()));
        when(accounts.findByEntryDateAndTypeIn(eq(date), anyCollection())).thenReturn(List.of(
                AccountEntry.builder().type(AccountEntryType.PAYMENT_RECEIVED).paymentMode("CASH").amount(bd("-300")).referenceType("BILL").build(),
                AccountEntry.builder().type(AccountEntryType.PAYMENT_RECEIVED).paymentMode("CASH").amount(bd("-75")).build(),
                AccountEntry.builder().type(AccountEntryType.PAYMENT_MADE).paymentMode("CASH").amount(bd("-50")).build()));
        when(returns.findByReturnDate(date)).thenReturn(List.of(
                SaleReturn.builder().refundMode(RefundMode.CASH).totalAmount(bd("25")).build(),
                SaleReturn.builder().refundMode(RefundMode.ACCOUNT).totalAmount(bd("99")).build()));
        when(movements.findByBusinessDateOrderByIdDesc(date)).thenReturn(List.of(
                CashMovement.builder().direction(CashMovement.Direction.IN).amount(bd("20")).build(),
                CashMovement.builder().direction(CashMovement.Direction.OUT).amount(bd("10")).build()));

        var result = service.summary(date);
        assertEquals(0, result.creditBilled().compareTo(bd("700")));
        assertEquals(0, result.counterReceipts().get("CASH").compareTo(bd("380")));
        assertEquals(0, result.accountReceipts().get("CASH").compareTo(bd("75")));
        assertEquals(0, result.expectedCash().compareTo(bd("490")));
        assertEquals(0, result.difference().compareTo(bd("10")));
        assertEquals(0, result.suggestedOpening().compareTo(bd("75")));
    }

    @Test
    void unknownOldPaymentDisablesExpectedAndDifference() {
        when(days.findByBusinessDate(date)).thenReturn(Optional.of(CashDay.builder().openingCash(bd("100")).countedCash(bd("100")).build()));
        when(bills.findBySaleDate(date)).thenReturn(List.of(OfflineSale.builder().paymentMode(PaymentMode.CASH).amountPaid(null).build()));
        var result = service.summary(date);
        assertEquals(1, result.unknownPaymentCount());
        assertNull(result.expectedCash());
        assertNull(result.difference());
    }

    @Test
    void voidedMovementsAreNotIncludedAndUnrecognizedPaymentModeIsIncomplete() {
        when(days.findByBusinessDate(date)).thenReturn(Optional.of(CashDay.builder().openingCash(bd("100")).build()));
        when(movements.findByBusinessDateOrderByIdDesc(date)).thenReturn(List.of(
                CashMovement.builder().direction(CashMovement.Direction.OUT).amount(bd("50")).voidedAt(LocalDateTime.now()).build()));
        when(accounts.findByEntryDateAndTypeIn(eq(date), anyCollection())).thenReturn(List.of(
                AccountEntry.builder().type(AccountEntryType.PAYMENT_RECEIVED).paymentMode("CREDIT").amount(bd("-20")).build()));
        var result = service.summary(date);
        assertEquals(1, result.unknownPaymentCount());
        assertEquals(0, result.manualCashOut().compareTo(BigDecimal.ZERO));
        assertNull(result.expectedCash());
    }

    @Test
    void refusesToOverwriteAnEditedCashDay() {
        when(days.findByBusinessDate(date)).thenReturn(Optional.of(CashDay.builder().version(3L).build()));
        assertThrows(ConflictException.class, () -> service.saveDay(date, new DailyCashService.DayInput(bd("10"), null, "", 2L), 1L));
        verify(days, never()).saveAndFlush(any());
    }

    private static BigDecimal bd(String value) { return new BigDecimal(value); }
}
