package com.devanshelectricals.kafka.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Fan-in contract: any service that owes the customer an email/SMS publishes
 * here instead of calling Notification Service directly, so a notification
 * failure can never fail checkout, order confirmation, or payment processing.
 * {@code channel} is a plain string ("EMAIL"/"SMS") rather than importing
 * Devansh Common's NotificationType enum, to keep this module dependency-free.
 */
public record NotificationRequestedEvent(
        UUID eventId,
        Long userId,
        String recipientEmail,
        String channel,
        String templateKey,
        Map<String, String> params,
        String correlationId,
        Instant occurredAt
) {
    public static NotificationRequestedEvent of(Long userId, String recipientEmail, String channel,
                                                  String templateKey, Map<String, String> params, String correlationId) {
        return new NotificationRequestedEvent(UUID.randomUUID(), userId, recipientEmail, channel,
                templateKey, params, correlationId, Instant.now());
    }
}
