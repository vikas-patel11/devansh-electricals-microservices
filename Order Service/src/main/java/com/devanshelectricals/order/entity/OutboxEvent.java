package com.devanshelectricals.order.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Transactional Outbox: written in the SAME local transaction as the Order/
 * OrderItem rows it describes, so "the order was created" and "the event
 * describing it exists" either both happen or neither does — unlike publishing
 * straight to Kafka inside the transaction (which can succeed in the DB but
 * fail to reach the broker, or vice versa). A separate poller
 * ({@code OutboxPublisher}) reads PENDING rows and actually sends them.
 */
@Entity
@Table(name = "outbox_events")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 20)
    private String aggregateType;

    @Column(nullable = false)
    private Long aggregateId;

    @Column(nullable = false, length = 60)
    private String eventType;

    @Column(nullable = false, length = 80)
    private String topic;

    /** Kafka message key — orderId as a string, so every event about the same order lands on the same partition and stays ordered. */
    @Column(nullable = false, length = 40)
    private String messageKey;

    // TEXT, not @Lob: on PostgreSQL, Hibernate maps a @Lob String to a large
    // object (oid), which can't be read outside a transaction — and the outbox
    // poller loads these rows outside one.
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Builder.Default
    @Column(nullable = false, length = 20)
    private OutboxStatus status = OutboxStatus.PENDING;

    @Builder.Default
    @Column(nullable = false)
    private int attempts = 0;

    private LocalDateTime publishedAt;

    @Column(length = 500)
    private String lastError;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
