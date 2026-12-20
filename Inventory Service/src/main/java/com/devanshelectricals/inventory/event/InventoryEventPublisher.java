package com.devanshelectricals.inventory.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.StockReleasedEvent;
import com.devanshelectricals.kafka.event.StockReservationFailedEvent;
import com.devanshelectricals.kafka.event.StockReservedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class InventoryEventPublisher {

    private final KafkaTemplate<String, Object> kafkaTemplate;

    public void publishReserved(Long orderId, String correlationId) {
        send(AppConstants.TOPIC_STOCK_RESERVED, orderId, StockReservedEvent.of(orderId, correlationId));
    }

    public void publishReservationFailed(Long orderId, String reason, List<Long> unavailableVariantIds, String correlationId) {
        send(AppConstants.TOPIC_STOCK_RESERVATION_FAILED, orderId,
                StockReservationFailedEvent.of(orderId, reason, unavailableVariantIds, correlationId));
    }

    public void publishReleased(Long orderId, String correlationId) {
        send(AppConstants.TOPIC_STOCK_RELEASED, orderId, StockReleasedEvent.of(orderId, correlationId));
    }

    private void send(String topic, Long key, Object event) {
        kafkaTemplate.send(topic, String.valueOf(key), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish {} for key {}", event.getClass().getSimpleName(), key, error);
                    } else {
                        log.debug("Published {} for key {}", event.getClass().getSimpleName(), key);
                    }
                });
    }
}
