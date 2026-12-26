package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.repository.PaymentRepository;
import com.devanshelectricals.payment.repository.RefundRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DailyPaymentServiceTest {
    @Test
    void reportsMockPaymentsSeparatelyFromRealCapturedAndRefunded() {
        PaymentRepository payments = mock(PaymentRepository.class);
        RefundRepository refunds = mock(RefundRepository.class);
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        when(payments.capturedByProvider(eq(PaymentStatus.SUCCESS), any(), any())).thenReturn(List.of(
                new Object[]{PaymentProvider.RAZORPAY, new BigDecimal("200")},
                new Object[]{PaymentProvider.MOCK, new BigDecimal("500")}));
        when(refunds.successfulByProvider(any(), any())).thenReturn(List.of(
                new Object[]{PaymentProvider.RAZORPAY, new BigDecimal("30")},
                new Object[]{PaymentProvider.MOCK, new BigDecimal("100")}));
        when(payments.countWithoutCaptureHistory(anyCollection(), eq(PaymentStatus.SUCCESS))).thenReturn(1L);
        var result = new DailyPaymentService(payments, refunds).summary(date);
        assertEquals(new BigDecimal("200"), result.captured());
        assertEquals(new BigDecimal("30"), result.refunded());
        assertEquals(new BigDecimal("500"), result.mockCaptured());
        assertEquals(new BigDecimal("100"), result.mockRefunded());
        assertEquals(1, result.missingCaptureHistory());
    }
}
