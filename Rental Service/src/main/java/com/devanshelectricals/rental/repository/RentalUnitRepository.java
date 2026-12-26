package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.RentalUnit;
import com.devanshelectricals.rental.enums.UnitStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RentalUnitRepository extends JpaRepository<RentalUnit, Long> {

    @Query("""
            select u from RentalUnit u join fetch u.property p
            where (:propertyId is null or p.id = :propertyId)
              and (:status is null or u.status = :status)
              and (:includeInactive = true or u.active = true)
              and (:search is null or lower(u.unitNumber) like :search or lower(p.name) like :search)
            order by p.name asc, u.unitNumber asc
            """)
    List<RentalUnit> search(@Param("propertyId") Long propertyId, @Param("status") UnitStatus status,
                            @Param("includeInactive") boolean includeInactive, @Param("search") String search);

    @Query("select u from RentalUnit u join fetch u.property order by u.property.name asc, u.unitNumber asc")
    List<RentalUnit> findAllWithProperty();

    boolean existsByPropertyIdAndUnitNumberIgnoreCase(Long propertyId, String unitNumber);

    boolean existsByPropertyIdAndUnitNumberIgnoreCaseAndIdNot(Long propertyId, String unitNumber, Long id);

    long countByPropertyIdAndActiveTrue(Long propertyId);
}
