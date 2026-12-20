package com.devanshelectricals.order.repository;

import com.devanshelectricals.order.entity.OutboxEvent;
import com.devanshelectricals.order.entity.OutboxStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OutboxEventRepository extends JpaRepository<OutboxEvent, Long> {

    // NOTE: single-instance polling assumed for this phase — running more than
    // one Order Service instance would need row-level locking here (e.g.
    // @Lock(PESSIMISTIC_WRITE) + SKIP LOCKED) so two pollers can't grab the same
    // row; not needed until this service is actually scaled horizontally.
    List<OutboxEvent> findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus status);
}
