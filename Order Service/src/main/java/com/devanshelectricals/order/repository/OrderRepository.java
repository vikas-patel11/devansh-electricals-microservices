package com.devanshelectricals.order.repository;

import com.devanshelectricals.order.entity.Order;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);

    Page<Order> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    Optional<Order> findByIdAndUserId(Long id, Long userId);

    Page<Order> findByStatusOrderByCreatedAtDesc(com.devanshelectricals.common.enums.OrderStatus status, Pageable pageable);

    Page<Order> findAllByOrderByCreatedAtDesc(Pageable pageable);

    /** Orders stuck waiting on Inventory past the timeout — see ReservationTimeoutJob. */
    java.util.List<Order> findTop100ByStatusAndUpdatedAtBefore(com.devanshelectricals.common.enums.OrderStatus status, java.time.LocalDateTime cutoff);
}
