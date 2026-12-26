package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.DepositTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DepositTransactionRepository extends JpaRepository<DepositTransaction, Long> {

    List<DepositTransaction> findByLeaseIdOrderByTxnDateAscIdAsc(Long leaseId);

    List<DepositTransaction> findAllByOrderByTxnDateAscIdAsc();

    Optional<DepositTransaction> findByPaymentId(Long paymentId);
}
