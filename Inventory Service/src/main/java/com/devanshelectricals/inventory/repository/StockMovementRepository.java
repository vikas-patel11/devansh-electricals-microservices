package com.devanshelectricals.inventory.repository;

import com.devanshelectricals.inventory.entity.StockMovement;
import com.devanshelectricals.inventory.enums.StockMovementType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {

    Page<StockMovement> findByVariantIdOrderByCreatedAtDesc(Long variantId, Pageable pageable);

    List<StockMovement> findByReferenceOrderIdAndType(Long referenceOrderId, StockMovementType type);

    Page<StockMovement> findAllByOrderByCreatedAtDesc(Pageable pageable);

    boolean existsByReferenceOrderIdAndType(Long referenceOrderId, StockMovementType type);

    boolean existsByReferenceOrderIdAndTypeIn(Long referenceOrderId, List<StockMovementType> types);
}
