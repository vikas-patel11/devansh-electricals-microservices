package com.devanshelectricals.payment.repository;

import com.devanshelectricals.payment.entity.Payment;
import com.devanshelectricals.payment.enums.PaymentProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.devanshelectricals.common.enums.PaymentStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByOrderId(Long orderId);

    Optional<Payment> findByProviderPaymentId(String providerPaymentId);

    Optional<Payment> findByProviderOrderId(String providerOrderId);

    List<Payment> findTop50ByStatusInAndProviderNotAndUpdatedAtBefore(
            java.util.Collection<PaymentStatus> statuses, PaymentProvider provider, LocalDateTime cutoff);

    @Query("""
            select p.provider, sum(p.amount) from Payment p
            where (select min(h.createdAt) from PaymentHistory h
                   where h.paymentId = p.id and h.status = :success and (h.source is null or h.source <> 'REFUND')) >= :from
              and (select min(h.createdAt) from PaymentHistory h
                   where h.paymentId = p.id and h.status = :success and (h.source is null or h.source <> 'REFUND')) < :to
            group by p.provider
            """)
    List<Object[]> capturedByProvider(@Param("success") PaymentStatus success,
                                      @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("""
            select count(p) from Payment p where p.status in :statuses
              and not exists (select h.id from PaymentHistory h where h.paymentId = p.id
                              and h.status = :success and (h.source is null or h.source <> 'REFUND'))
            """)
    long countWithoutCaptureHistory(@Param("statuses") java.util.Collection<PaymentStatus> statuses,
                                    @Param("success") PaymentStatus success);
}
