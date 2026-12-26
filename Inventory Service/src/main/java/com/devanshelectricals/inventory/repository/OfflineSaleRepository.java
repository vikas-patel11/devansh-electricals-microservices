package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.OfflineSale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface OfflineSaleRepository extends JpaRepository<OfflineSale, Long> {
    List<OfflineSale> findBySaleDate(LocalDate date);

    /** pattern: lower-case LIKE on bill number / customer name / phone ("%" for all). */
    @Query("""
            SELECT o FROM OfflineSale o
             WHERE o.saleDate BETWEEN :from AND :to
               AND (LOWER(COALESCE(o.billNumber, '')) LIKE :pattern
                    OR LOWER(COALESCE(o.customerName, '')) LIKE :pattern
                    OR COALESCE(o.customerPhone, '') LIKE :pattern)
            """)
    Page<OfflineSale> search(@Param("from") LocalDate from, @Param("to") LocalDate to,
                             @Param("pattern") String pattern, Pageable pageable);
}
