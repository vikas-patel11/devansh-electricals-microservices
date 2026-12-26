package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.TenantDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TenantDocumentRepository extends JpaRepository<TenantDocument, Long> {

    List<TenantDocument> findByTenantIdOrderByCreatedAtDesc(Long tenantId);

    Optional<TenantDocument> findByIdAndTenantId(Long id, Long tenantId);
}
