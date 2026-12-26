package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.RentPayment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface RentPaymentRepository extends JpaRepository<RentPayment, Long> {

    @Query(value = """
            select p from RentPayment p join fetch p.lease l join fetch l.tenant join fetch l.unit u join fetch u.property
            where (:includeVoided = true or p.voided = false)
              and (:leaseId is null or l.id = :leaseId)
              and (:tenantId is null or p.tenantId = :tenantId)
              and (cast(:fromDate as date) is null or p.receivedOn >= :fromDate)
              and (cast(:toDate as date) is null or p.receivedOn <= :toDate)
            order by p.receivedOn desc, p.id desc
            """,
            countQuery = """
            select count(p) from RentPayment p join p.lease l
            where (:includeVoided = true or p.voided = false)
              and (:leaseId is null or l.id = :leaseId)
              and (:tenantId is null or p.tenantId = :tenantId)
              and (cast(:fromDate as date) is null or p.receivedOn >= :fromDate)
              and (cast(:toDate as date) is null or p.receivedOn <= :toDate)
            """)
    Page<RentPayment> search(@Param("leaseId") Long leaseId, @Param("tenantId") Long tenantId,
                             @Param("fromDate") LocalDate from, @Param("toDate") LocalDate to,
                             @Param("includeVoided") boolean includeVoided, Pageable pageable);

    /** Payments with money not yet allocated (advances), oldest first. */
    @Query("""
            select p from RentPayment p where p.lease.id in :leaseIds and p.voided = false and p.amount > p.allocatedAmount
            order by p.receivedOn asc, p.id asc
            """)
    List<RentPayment> findWithUnallocated(@Param("leaseIds") Collection<Long> leaseIds);

    @Query("select p from RentPayment p where p.voided = false and p.amount > p.allocatedAmount")
    List<RentPayment> findAllWithUnallocated();

    List<RentPayment> findByLeaseIdAndVoidedFalseOrderByReceivedOnAscIdAsc(Long leaseId);

    @Query("""
            select p from RentPayment p join fetch p.lease l join fetch l.unit u join fetch u.property
            where p.voided = false and p.receivedOn between :from and :to
            """)
    List<RentPayment> findReceivedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
