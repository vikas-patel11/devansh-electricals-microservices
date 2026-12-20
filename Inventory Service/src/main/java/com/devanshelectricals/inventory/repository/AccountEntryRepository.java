package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.AccountEntry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AccountEntryRepository extends JpaRepository<AccountEntry, Long> {

    Page<AccountEntry> findByPartyIdOrderByIdDesc(Long partyId, Pageable pageable);

    boolean existsByPartyId(Long partyId);
}
