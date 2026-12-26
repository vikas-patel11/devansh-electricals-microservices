package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.CashDay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface CashDayRepository extends JpaRepository<CashDay, Long> {
    Optional<CashDay> findByBusinessDate(LocalDate date);
}
