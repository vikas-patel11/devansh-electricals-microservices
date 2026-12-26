package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.repository.PaymentRepository;
import com.devanshelectricals.payment.repository.RefundRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DailyPaymentService {
    private final PaymentRepository payments;
    private final RefundRepository refunds;

    public record Summary(LocalDate date, String timestampZone, BigDecimal captured, BigDecimal refunded,
                          BigDecimal mockCaptured, BigDecimal mockRefunded, long missingCaptureHistory) {}

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Summary summary(LocalDate date) {
        ZoneId businessZone = ZoneId.of("Asia/Kolkata");
        ZoneId serverZone = ZoneId.systemDefault();
        if (date == null || date.isAfter(LocalDate.now(businessZone))) throw new BadRequestException("Choose today or an earlier date");
        var start = date.atStartOfDay(businessZone).withZoneSameInstant(serverZone).toLocalDateTime();
        var end = date.plusDays(1).atStartOfDay(businessZone).withZoneSameInstant(serverZone).toLocalDateTime();
        Map<PaymentProvider, BigDecimal> captured = totals(payments.capturedByProvider(PaymentStatus.SUCCESS, start, end));
        Map<PaymentProvider, BigDecimal> refunded = totals(refunds.successfulByProvider(start, end));
        long missing = payments.countWithoutCaptureHistory(EnumSet.of(PaymentStatus.SUCCESS, PaymentStatus.REFUND_PENDING, PaymentStatus.REFUNDED), PaymentStatus.SUCCESS);
        return new Summary(date, serverZone.getId(), realTotal(captured), realTotal(refunded),
                captured.getOrDefault(PaymentProvider.MOCK, BigDecimal.ZERO), refunded.getOrDefault(PaymentProvider.MOCK, BigDecimal.ZERO), missing);
    }

    private static Map<PaymentProvider, BigDecimal> totals(List<Object[]> rows) {
        Map<PaymentProvider, BigDecimal> result = new EnumMap<>(PaymentProvider.class);
        for (Object[] row : rows) result.put((PaymentProvider) row[0], (BigDecimal) row[1]);
        return result;
    }

    private static BigDecimal realTotal(Map<PaymentProvider, BigDecimal> rows) {
        return rows.entrySet().stream().filter(e -> e.getKey() != PaymentProvider.MOCK)
                .map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
