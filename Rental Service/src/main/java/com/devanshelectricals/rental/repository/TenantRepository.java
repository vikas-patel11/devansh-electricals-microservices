package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.Tenant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TenantRepository extends JpaRepository<Tenant, Long> {

    @Query("""
            select t from Tenant t
            where (:includeInactive = true or t.active = true)
              and (:search is null or lower(t.name) like :search or lower(coalesce(t.contactPerson, '')) like :search
                   or coalesce(t.phone, '') like :search or lower(coalesce(t.gstin, '')) like :search)
            order by t.active desc, t.name asc
            """)
    Page<Tenant> search(@Param("search") String search, @Param("includeInactive") boolean includeInactive, Pageable pageable);
}
