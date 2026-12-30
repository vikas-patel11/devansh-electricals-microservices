package com.devanshelectricals.payment.repository;

import com.devanshelectricals.payment.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.time.LocalDateTime;

@Repository
public interface RefundRepository extends JpaRepository<Refund, Long> {
    List<Refund> findByPaymentId(Long paymentId);

    @Query("""
            select p.provider, sum(r.amount) from Refund r, Payment p
            where r.paymentId = p.id and r.status = 'SUCCESS'
              and coalesce(r.completedAt, r.createdAt) >= :from and coalesce(r.completedAt, r.createdAt) < :to
            group by p.provider
            """)
    List<Object[]> successfulByProvider(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
