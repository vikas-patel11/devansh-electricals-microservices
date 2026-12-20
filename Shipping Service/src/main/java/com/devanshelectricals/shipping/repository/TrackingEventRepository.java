package com.devanshelectricals.shipping.repository;

import com.devanshelectricals.shipping.entity.TrackingEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TrackingEventRepository extends JpaRepository<TrackingEvent, Long> {
    List<TrackingEvent> findByShipmentIdOrderByCreatedAtAsc(Long shipmentId);
}
