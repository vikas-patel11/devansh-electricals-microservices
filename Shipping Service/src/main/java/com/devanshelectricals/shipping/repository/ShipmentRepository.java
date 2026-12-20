package com.devanshelectricals.shipping.repository;

import com.devanshelectricals.shipping.entity.Shipment;
import com.devanshelectricals.shipping.enums.ShipmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    Optional<Shipment> findByOrderId(Long orderId);

    boolean existsByOrderId(Long orderId);

    boolean existsByShipmentNumber(String shipmentNumber);

    Page<Shipment> findByStatusOrderByCreatedAtAsc(ShipmentStatus status, Pageable pageable);

    Page<Shipment> findAllByOrderByCreatedAtDesc(Pageable pageable);
}
