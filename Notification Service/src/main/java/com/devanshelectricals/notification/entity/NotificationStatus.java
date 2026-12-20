package com.devanshelectricals.notification.entity;

public enum NotificationStatus {
    PENDING,
    SENT,
    /** Will be retried by the scheduler until {@code attempts} reaches the max. */
    FAILED,
    /** Retries exhausted — visible to admins, retryable manually. */
    ABANDONED
}
