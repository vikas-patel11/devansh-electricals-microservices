package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.entity.PaymentHistory;
import com.devanshelectricals.payment.entity.Refund;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.repository.PaymentHistoryRepository;
import com.devanshelectricals.payment.repository.PaymentRepository;
import com.devanshelectricals.payment.repository.RefundRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=create-drop", "spring.sql.init.mode=never", "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"})
@Import(DailyPaymentService.class)
class DailyPaymentRepositoryTest {
    @Autowired private DailyPaymentService service;
    @Autowired private PaymentRepository payments;
    @Autowired private PaymentHistoryRepository history;
    @Autowired private RefundRepository refunds;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void captureDateIsFirstSuccessAndRefundsAndMocksAreSeparate() {
        LocalDate date = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1);
        Payment old = payment(1, PaymentProvider.RAZORPAY, PaymentStatus.REFUNDED, "200");
        Payment real = payment(2, PaymentProvider.RAZORPAY, PaymentStatus.SUCCESS, "300");
        Payment mock = payment(3, PaymentProvider.MOCK, PaymentStatus.SUCCESS, "500");
        payment(4, PaymentProvider.RAZORPAY, PaymentStatus.SUCCESS, "700");
        history(old, "CALLBACK", date.minusDays(1));
        history(real, "CALLBACK", date);
        history(real, "REFUND", date);
        history(mock, "CALLBACK", date);
        Refund refund = refunds.saveAndFlush(Refund.builder().paymentId(old.getId()).orderId(old.getOrderId())
                .amount(new BigDecimal("30")).status("SUCCESS").correlationId("refund").build());
        jdbc.update("update refunds set created_at=? where id=?", serverNoon(date), refund.getId());

        DailyPaymentService.Summary result = service.summary(date);
        assertEquals(0, result.captured().compareTo(new BigDecimal("300")));
        assertEquals(0, result.mockCaptured().compareTo(new BigDecimal("500")));
        assertEquals(0, result.refunded().compareTo(new BigDecimal("30")));
        assertEquals(1, result.missingCaptureHistory());
    }

    private Payment payment(long order, PaymentProvider provider, PaymentStatus status, String value) {
        return payments.saveAndFlush(Payment.builder().orderId(order).orderNumber("order-" + order).userId(1L)
                .amount(new BigDecimal(value)).provider(provider).status(status).correlationId("correlation-" + order).build());
    }

    private void history(Payment payment, String source, LocalDate date) {
        PaymentHistory row = history.saveAndFlush(PaymentHistory.builder().paymentId(payment.getId()).status(PaymentStatus.SUCCESS).source(source).build());
        LocalDateTime time = serverNoon(date);
        jdbc.update("update payment_history set created_at=? where id=?", time, row.getId());
    }

    private LocalDateTime serverNoon(LocalDate date) {
        return date.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }
}
