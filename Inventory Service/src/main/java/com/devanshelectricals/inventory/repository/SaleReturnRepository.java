package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.SaleReturn;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SaleReturnRepository extends JpaRepository<SaleReturn, Long> {

    List<SaleReturn> findByOfflineSaleIdOrderByIdAsc(Long offlineSaleId);
}
