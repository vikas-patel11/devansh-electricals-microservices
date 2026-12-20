package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.Party;
import com.devanshelectricals.inventory.enums.PartyType;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PartyRepository extends JpaRepository<Party, Long> {

    Optional<Party> findByIdAndType(Long id, PartyType type);

    @Query("SELECT p FROM Party p WHERE p.type = :type AND LOWER(p.name) = LOWER(:name) AND (p.deleted IS NULL OR p.deleted = false) ORDER BY p.id")
    List<Party> findActiveByName(@Param("type") PartyType type, @Param("name") String name);

    /** Row-locked, for posting a ledger entry (balance read and written together). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Party p WHERE p.id = :id")
    Optional<Party> findForUpdate(@Param("id") Long id);

    /**
     * pattern: lower-case LIKE on name / phone / GSTIN ("%" for all).
     * dueOnly: only parties with a positive balance.
     */
    @Query("""
            SELECT p FROM Party p
             WHERE p.type = :type
               AND (p.deleted IS NULL OR p.deleted = false)
               AND (:includeInactive = true OR p.active = true)
               AND (:dueOnly = false OR p.balance > 0)
               AND (LOWER(p.name) LIKE :pattern
                    OR COALESCE(p.phone, '') LIKE :pattern
                    OR LOWER(COALESCE(p.gstin, '')) LIKE :pattern)
            """)
    Page<Party> search(@Param("type") PartyType type, @Param("pattern") String pattern,
                       @Param("dueOnly") boolean dueOnly, @Param("includeInactive") boolean includeInactive,
                       Pageable pageable);

    /** [sum of positive balances, number of parties with a positive balance, sum of negative balances] */
    @Query("""
            SELECT SUM(CASE WHEN p.balance > 0 THEN p.balance ELSE 0 END),
                   SUM(CASE WHEN p.balance > 0 THEN 1 ELSE 0 END),
                   SUM(CASE WHEN p.balance < 0 THEN p.balance ELSE 0 END)
              FROM Party p
             WHERE p.type = :type
            """)
    List<Object[]> balanceTotals(@Param("type") PartyType type);
}
