package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.SaleReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.time.LocalDate;

@Repository
public interface SaleReturnRepository extends JpaRepository<SaleReturn, Long> {

    List<SaleReturn> findByOfflineSaleIdOrderByIdAsc(Long offlineSaleId);

    List<SaleReturn> findByReturnDate(LocalDate date);
}
