package com.devanshelectricals.payment.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * Dedup ledger for inbound provider webhook calls, keyed by the provider's
 * own event id (Razorpay sends {@code x-razorpay-event-id}; the mock
 * provider never calls this endpoint at all — see MockPaymentProvider). A
 * webhook provider retries a delivery until it gets a 2xx, so the same
 * event id can legitimately arrive more than once.
 */
@Entity
@Table(name = "processed_webhooks", uniqueConstraints = @UniqueConstraint(columnNames = "provider_event_id"))
public class ProcessedWebhook {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "provider_event_id", nullable = false, unique = true, length = 100)
    private String providerEventId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime receivedAt;

    protected ProcessedWebhook() {
    }

    public ProcessedWebhook(String providerEventId) {
        this.providerEventId = providerEventId;
    }
}
