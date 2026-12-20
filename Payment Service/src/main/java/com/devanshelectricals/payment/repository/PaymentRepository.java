package com.devanshelectricals.payment.repository;

import com.devanshelectricals.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderId(Long orderId);

    Optional<Payment> findByProviderPaymentId(String providerPaymentId);

    Optional<Payment> findByProviderOrderId(String providerOrderId);

    java.util.List<Payment> findTop50ByStatusInAndUpdatedAtBefore(
            java.util.Collection<com.devanshelectricals.common.enums.PaymentStatus> statuses, java.time.LocalDateTime cutoff);
}
