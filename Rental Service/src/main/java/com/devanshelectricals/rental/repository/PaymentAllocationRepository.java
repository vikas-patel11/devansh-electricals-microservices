package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.PaymentAllocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, Long> {

    @Query("select a from PaymentAllocation a join fetch a.invoice where a.payment.id = :paymentId order by a.id")
    List<PaymentAllocation> findByPaymentId(@Param("paymentId") Long paymentId);

    @Query("select a from PaymentAllocation a join fetch a.payment where a.invoice.id = :invoiceId order by a.id")
    List<PaymentAllocation> findByInvoiceId(@Param("invoiceId") Long invoiceId);
}
