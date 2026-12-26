package com.devanshelectricals.rental.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.NotificationRequestedEvent;
import com.devanshelectricals.rental.config.RentalProperties;
import com.devanshelectricals.rental.entity.Tenant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sends tenant emails/SMS through Notification Service's fan-in topic.
 * Tenants have no app account, so the event carries the address directly
 * (userId stays null). Published after commit and never throws: a Kafka or
 * mail problem can't roll back a payment or stop the billing job.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RentalNotifier {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final RentalProperties properties;

    /** @return true if at least one channel was queued. */
    public boolean notifyTenant(Tenant tenant, String templateKey, Map<String, String> params) {
        if (!properties.notifications().enabled()) {
            return false;
        }
        Map<String, String> all = new HashMap<>(params);
        all.putIfAbsent("tenantName", tenant.getName());
        String correlationId = UUID.randomUUID().toString();
        boolean queued = false;
        if (hasText(tenant.getEmail())) {
            publishAfterCommit(NotificationRequestedEvent.of(null, tenant.getEmail(), "EMAIL", templateKey, all, correlationId));
            queued = true;
        }
        if (properties.notifications().smsEnabled() && hasText(tenant.getPhone())) {
            publishAfterCommit(NotificationRequestedEvent.of(null, tenant.getPhone(), "SMS", templateKey, all, correlationId));
            queued = true;
        }
        return queued;
    }

    public boolean canReach(Tenant tenant) {
        return properties.notifications().enabled()
                && (hasText(tenant.getEmail()) || (properties.notifications().smsEnabled() && hasText(tenant.getPhone())));
    }

    private void publishAfterCommit(NotificationRequestedEvent event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
    }

    private void send(NotificationRequestedEvent event) {
        try {
            kafkaTemplate.send(AppConstants.TOPIC_NOTIFICATION_REQUESTED, event.eventId().toString(), event)
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.error("Could not publish rental notification {} ({})", event.templateKey(), event.channel(), error);
                        }
                    });
        } catch (Exception ex) {
            log.error("Could not publish rental notification {} ({})", event.templateKey(), event.channel(), ex);
        }
    }

    private static boolean hasText(String s) {
        return s != null && !s.isBlank();
    }
}
