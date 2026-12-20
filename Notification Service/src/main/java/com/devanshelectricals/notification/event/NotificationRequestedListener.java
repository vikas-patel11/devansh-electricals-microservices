package com.devanshelectricals.notification.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.NotificationRequestedEvent;
import com.devanshelectricals.notification.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * The single fan-in point. Never throws: a notification problem must never
 * cause Kafka redelivery storms, and — because every other service only
 * publishes and moves on — can never fail checkout, payment or shipping.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationRequestedListener {

    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_NOTIFICATION_REQUESTED, groupId = "notification-service")
    public void onNotificationRequested(String payload) {
        try {
            NotificationRequestedEvent event = objectMapper.readValue(payload, NotificationRequestedEvent.class);
            notificationService.accept(event);
        } catch (Exception ex) {
            log.error("Could not process notification request, dropping: {}", payload, ex);
        }
    }
}
