package com.devanshelectricals.shipping.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** After-commit publishing, same pattern as Payment/Product Service. Key = orderId. */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShippingEventPublisher {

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
        kafkaTemplate.send(topic, String.valueOf(orderId), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish {} for orderId={}", event.getClass().getSimpleName(), orderId, error);
                    }
                });
    }
}
