package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.RentChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface RentChangeRepository extends JpaRepository<RentChange, Long> {

    List<RentChange> findByLeaseIdOrderByEffectiveFromDescIdDesc(Long leaseId);

    @Query("select c from RentChange c join fetch c.lease where c.applied = false and c.effectiveFrom <= :today order by c.effectiveFrom asc, c.id asc")
    List<RentChange> findPendingDue(@Param("today") LocalDate today);

    boolean existsByLeaseIdAndAppliedFalse(Long leaseId);
}
