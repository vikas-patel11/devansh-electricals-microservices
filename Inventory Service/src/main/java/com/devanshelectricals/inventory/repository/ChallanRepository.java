package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.Challan;
import com.devanshelectricals.inventory.enums.ChallanEnums;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;

@Repository
public interface ChallanRepository extends JpaRepository<Challan, Long> {

    @EntityGraph(attributePaths = "lines")
    Optional<Challan> findWithLinesById(Long id);

    /** pattern: lower-case LIKE on challan no. / party / reference / vehicle ("%" for all). */
    @Query("""
            SELECT c FROM Challan c
             WHERE c.challanDate BETWEEN :from AND :to
               AND c.direction IN :directions
               AND c.status IN :statuses
               AND (LOWER(COALESCE(c.challanNumber, '')) LIKE :pattern
                    OR LOWER(c.partyName) LIKE :pattern
                    OR LOWER(COALESCE(c.referenceNumber, '')) LIKE :pattern
                    OR LOWER(COALESCE(c.vehicleNumber, '')) LIKE :pattern)
            """)
    Page<Challan> search(@Param("from") LocalDate from, @Param("to") LocalDate to,
                         @Param("directions") Collection<ChallanEnums.Direction> directions,
                         @Param("statuses") Collection<ChallanEnums.Status> statuses,
                         @Param("pattern") String pattern, Pageable pageable);
}
