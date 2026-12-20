package com.devanshelectricals.notification.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * One row per requested notification. The unique {@code eventId} is the
 * duplicate-prevention guarantee: a redelivered NotificationRequestedEvent
 * can never produce a second email, because the second insert fails.
 */
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_user", columnList = "userId"),
        @Index(name = "idx_notification_retry", columnList = "status,nextAttemptAt")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 36)
    private String eventId;

    private Long userId;

    /** Resolved email/mobile; null until resolved (may be filled on a later retry). */
    private String recipient;

    @Column(nullable = false, length = 10)
    private String channel;

    @Column(nullable = false, length = 60)
    private String templateKey;

    /** Template parameters as JSON, kept so a retry re-renders exactly what was requested. */
    @Column(columnDefinition = "TEXT") // not @Lob — see OutboxEvent in Order Service for why
    private String paramsJson;

    private String subject;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private NotificationStatus status = NotificationStatus.PENDING;

    @Builder.Default
    private int attempts = 0;

    @Column(length = 500)
    private String lastError;

    private LocalDateTime nextAttemptAt;

    private LocalDateTime sentAt;

    @Column(length = 36)
    private String correlationId;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
