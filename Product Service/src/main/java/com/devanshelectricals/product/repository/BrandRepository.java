package com.devanshelectricals.product.repository;

import com.devanshelectricals.product.entity.Brand;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BrandRepository extends JpaRepository<Brand, Long> {

    List<Brand> findByActiveTrue();

    Optional<Brand> findByNameIgnoreCase(String name);
}
