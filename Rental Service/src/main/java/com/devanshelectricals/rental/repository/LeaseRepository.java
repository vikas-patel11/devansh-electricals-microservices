package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.Lease;
import com.devanshelectricals.rental.enums.LeaseStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface LeaseRepository extends JpaRepository<Lease, Long> {

    @Query(value = """
            select l from Lease l join fetch l.unit u join fetch u.property p join fetch l.tenant t
            where (:status is null or l.status = :status)
              and (:propertyId is null or p.id = :propertyId)
              and (:unitId is null or u.id = :unitId)
              and (:tenantId is null or t.id = :tenantId)
              and (:search is null or lower(t.name) like :search or lower(u.unitNumber) like :search
                   or lower(coalesce(l.leaseNumber, '')) like :search)
            """,
            countQuery = """
            select count(l) from Lease l join l.unit u join u.property p join l.tenant t
            where (:status is null or l.status = :status)
              and (:propertyId is null or p.id = :propertyId)
              and (:unitId is null or u.id = :unitId)
              and (:tenantId is null or t.id = :tenantId)
              and (:search is null or lower(t.name) like :search or lower(u.unitNumber) like :search
                   or lower(coalesce(l.leaseNumber, '')) like :search)
            """)
    Page<Lease> search(@Param("status") LeaseStatus status, @Param("propertyId") Long propertyId,
                       @Param("unitId") Long unitId, @Param("tenantId") Long tenantId,
                       @Param("search") String search, Pageable pageable);

    @Query("select l from Lease l join fetch l.unit u join fetch u.property join fetch l.tenant where l.status in :statuses")
    List<Lease> findByStatusIn(@Param("statuses") Collection<LeaseStatus> statuses);

    @Query("select l from Lease l join fetch l.unit u join fetch u.property join fetch l.tenant")
    List<Lease> findAllWithDetails();

    boolean existsByUnitIdAndStatusIn(Long unitId, Collection<LeaseStatus> statuses);

    boolean existsByTenantIdAndStatusIn(Long tenantId, Collection<LeaseStatus> statuses);

    List<Lease> findByTenantIdOrderByStartDateDesc(Long tenantId);

    @Query("select l from Lease l where l.status in :statuses and l.nextEscalationDate is not null and l.nextEscalationDate <= :today")
    List<Lease> findDueForEscalation(@Param("statuses") Collection<LeaseStatus> statuses, @Param("today") LocalDate today);
}
