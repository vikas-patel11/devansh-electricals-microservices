package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.RentalProperty;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RentalPropertyRepository extends JpaRepository<RentalProperty, Long> {

    List<RentalProperty> findAllByOrderByActiveDescNameAsc();

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    boolean existsByNameIgnoreCase(String name);
}
