package com.devanshelectricals.rental.repository;

import com.devanshelectricals.rental.entity.ElectricityBill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ElectricityBillRepository extends JpaRepository<ElectricityBill, UUID> {
    List<ElectricityBill> findAllByUnitId(Long unitId);
    Optional<ElectricityBill> findByIdAndUnitId(UUID id, Long unitId);
}
