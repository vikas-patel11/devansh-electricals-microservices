package com.devanshelectricals.payment.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Publishes only AFTER the surrounding DB transaction commits — same idiom
 * as Product Service's ProductEventPublisher. Payment Service uses this
 * lighter after-commit pattern rather than a full outbox table (Order
 * Service has the full outbox); the trade-off is that an event can be lost
 * if the process dies between commit and send. Reconciliation
 * ({@code POST /api/payments/admin/{id}/reconcile}) plus Order Service's own
 * state are the recovery path for that window.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PaymentEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishAfterCommit(String topic, Long orderId, Object event) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(topic, orderId, event);
                }
            });
        } else {
            send(topic, orderId, event);
        }
    }

    private void send(String topic, Long orderId, Object event) {
        // orderId as the key keeps every event about one order on one partition, in order.
        kafkaTemplate.send(topic, String.valueOf(orderId), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish {} for orderId={}", event.getClass().getSimpleName(), orderId, error);
                    } else {
                        log.debug("Published {} for orderId={}", event.getClass().getSimpleName(), orderId);
                    }
                });
    }
}
