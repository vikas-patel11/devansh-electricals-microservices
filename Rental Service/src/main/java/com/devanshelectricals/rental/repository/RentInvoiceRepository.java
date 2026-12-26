package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.RentInvoice;
import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.enums.InvoiceType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface RentInvoiceRepository extends JpaRepository<RentInvoice, Long> {

    boolean existsByLeaseIdAndPeriodMonthAndType(Long leaseId, String periodMonth, InvoiceType type);

    @Query("""
            select count(i) > 0 from RentInvoice i
            where i.lease.id = :leaseId and i.type = com.devanshelectricals.rental.enums.InvoiceType.RENT
              and i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED
              and i.periodStart <= :end and i.periodEnd >= :start
            """)
    boolean existsOverlappingRent(@Param("leaseId") Long leaseId, @Param("start") LocalDate start, @Param("end") LocalDate end);

    @Query(value = """
            select i from RentInvoice i join fetch i.lease l join fetch l.tenant join fetch l.unit u join fetch u.property
            where (:status is null or i.status = :status)
              and (:openOnly = false or (i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED and i.totalAmount > i.paidAmount))
              and (:leaseId is null or l.id = :leaseId)
              and (:tenantId is null or i.tenantId = :tenantId)
              and (:propertyId is null or u.property.id = :propertyId)
              and (:month is null or i.periodMonth = :month)
            order by i.dueDate desc, i.id desc
            """,
            countQuery = """
            select count(i) from RentInvoice i join i.lease l join l.unit u
            where (:status is null or i.status = :status)
              and (:openOnly = false or (i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED and i.totalAmount > i.paidAmount))
              and (:leaseId is null or l.id = :leaseId)
              and (:tenantId is null or i.tenantId = :tenantId)
              and (:propertyId is null or u.property.id = :propertyId)
              and (:month is null or i.periodMonth = :month)
            """)
    Page<RentInvoice> search(@Param("status") InvoiceStatus status, @Param("openOnly") boolean openOnly,
                             @Param("leaseId") Long leaseId, @Param("tenantId") Long tenantId,
                             @Param("propertyId") Long propertyId, @Param("month") String month, Pageable pageable);

    /** Open invoices of one lease, oldest due first — the order payments are allocated in. */
    @Query("""
            select i from RentInvoice i where i.lease.id in :leaseIds
              and i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED and i.totalAmount > i.paidAmount
            order by i.dueDate asc, i.id asc
            """)
    List<RentInvoice> findOpenByLeases(@Param("leaseIds") Collection<Long> leaseIds);

    @Query("""
            select i from RentInvoice i where i.tenantId = :tenantId
              and i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED and i.totalAmount > i.paidAmount
            """)
    List<RentInvoice> findOpenByTenant(@Param("tenantId") Long tenantId);

    List<RentInvoice> findByLeaseIdOrderByIssueDateAscIdAsc(Long leaseId);

    /** Unpaid invoices whose due date has passed (grace days are checked per lease in code). */
    @Query("""
            select i from RentInvoice i join fetch i.lease l
            where i.status in :statuses and i.dueDate < :today and i.totalAmount > i.paidAmount
            """)
    List<RentInvoice> findUnpaidDueBefore(@Param("statuses") Collection<InvoiceStatus> statuses, @Param("today") LocalDate today);

    @Query("""
            select i from RentInvoice i join fetch i.lease l join fetch l.tenant join fetch l.unit u join fetch u.property
            where i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED and i.totalAmount > i.paidAmount
            """)
    List<RentInvoice> findAllOpen();

    @Query("""
            select i from RentInvoice i join fetch i.lease l join fetch l.tenant
            where i.status in :statuses and i.dueDate = :dueDate and i.totalAmount > i.paidAmount
            """)
    List<RentInvoice> findUnpaidDueOn(@Param("statuses") Collection<InvoiceStatus> statuses, @Param("dueDate") LocalDate dueDate);

    @Query("""
            select i from RentInvoice i join fetch i.lease l join fetch l.tenant
            where i.status = com.devanshelectricals.rental.enums.InvoiceStatus.OVERDUE and i.totalAmount > i.paidAmount
            """)
    List<RentInvoice> findOverdue();

    @Query("""
            select i from RentInvoice i
            where i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED
              and i.issueDate between :from and :to
            """)
    List<RentInvoice> findIssuedBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Rent invoices extending beyond the tenant's last day. */
    @Query("""
            select i from RentInvoice i where i.lease.id = :leaseId
              and i.type = com.devanshelectricals.rental.enums.InvoiceType.RENT
              and i.status <> com.devanshelectricals.rental.enums.InvoiceStatus.CANCELLED
              and i.periodEnd > :after
            """)
    List<RentInvoice> findRentEndingAfter(@Param("leaseId") Long leaseId, @Param("after") LocalDate after);
}
