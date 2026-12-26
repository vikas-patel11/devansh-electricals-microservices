package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.CashMovement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface CashMovementRepository extends JpaRepository<CashMovement, Long> {
    List<CashMovement> findByBusinessDateOrderByIdDesc(LocalDate date);
}
