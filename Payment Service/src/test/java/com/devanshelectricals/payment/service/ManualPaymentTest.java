package com.devanshelectricals.payment.service;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.PaymentMethod;
import com.devanshelectricals.common.enums.PaymentStatus;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import com.devanshelectricals.payment.event.PaymentEventPublisher;
import com.devanshelectricals.payment.provider.PaymentGatewayProvider;
import com.devanshelectricals.payment.repository.PaymentHistoryRepository;
import com.devanshelectricals.payment.repository.PaymentRepository;
import com.devanshelectricals.payment.repository.ProcessedWebhookRepository;
import com.devanshelectricals.payment.repository.RefundRepository;
import com.devanshelectricals.payment.service.impl.PaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ManualPaymentTest {
    private final PaymentRepository payments = mock(PaymentRepository.class);
    private final PaymentGatewayProvider gateway = mock(PaymentGatewayProvider.class);
    private final PaymentEventPublisher publisher = mock(PaymentEventPublisher.class);
    private final PaymentServiceImpl service = new PaymentServiceImpl(payments, mock(PaymentHistoryRepository.class),
            mock(RefundRepository.class), mock(ProcessedWebhookRepository.class), gateway, publisher);
    private Payment payment;

    @BeforeEach
    void startCashOnDelivery() {
        when(payments.save(any())).thenAnswer(call -> {
            payment = call.getArgument(0);
            payment.setId(1L);
            return payment;
        });
        service.startPayment(7L, "DE-7", 3L, new BigDecimal("500"), PaymentMethod.COD, "correlation");
        when(payments.findById(1L)).thenReturn(Optional.of(payment));
        when(payments.findByOrderId(7L)).thenReturn(Optional.of(payment));
    }

    @Test
    void cashOnDeliveryStaysUnpaidUntilCashIsConfirmed() {
        assertEquals(PaymentProvider.MANUAL, payment.getProvider());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        verify(gateway, never()).initiatePayment(any());

        service.acceptCashOnDelivery(1L);
        // The order is confirmed for shipping, but no money is recorded yet.
        verify(publisher).publishAfterCommit(eq(AppConstants.TOPIC_PAYMENT_SUCCEEDED), eq(7L), any());
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertThrows(ConflictException.class, () -> service.acceptCashOnDelivery(1L));
        assertThrows(ConflictException.class, () -> service.rejectUnreceived(1L));

        service.confirmReceived(1L);
        assertEquals(PaymentStatus.SUCCESS, payment.getStatus());
    }

    @Test
    void cancellingBeforeCashIsCollectedClosesThePayment() {
        service.refundForOrder(7L, payment.getAmount(), "Order cancelled", "correlation");

        assertEquals(PaymentStatus.FAILED, payment.getStatus());
        assertThrows(ConflictException.class, () -> service.confirmReceived(1L));
    }

    @Test
    void refundOfCollectedCashWaitsForTheShopToSendIt() {
        service.confirmReceived(1L);
        service.refund(1L, null, "Returned", null);

        assertEquals(PaymentStatus.REFUND_PENDING, payment.getStatus());
        verify(gateway, never()).refund(any(), any());

        service.markRefunded(1L);
        assertEquals(PaymentStatus.REFUNDED, payment.getStatus());
    }
}
