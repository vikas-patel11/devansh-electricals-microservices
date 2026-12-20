package com.devanshelectricals.notification.service;

import com.devanshelectricals.notification.client.UserContact;
import com.devanshelectricals.notification.client.UserContactClient;
import com.devanshelectricals.notification.entity.Notification;
import com.devanshelectricals.notification.entity.NotificationStatus;
import com.devanshelectricals.notification.repository.NotificationRepository;
import com.devanshelectricals.notification.sender.NotificationSender;
import com.devanshelectricals.notification.template.RenderedMessage;
import com.devanshelectricals.notification.template.TemplateRenderer;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Attempts delivery of one stored notification. A separate bean from
 * NotificationServiceImpl so {@code @Transactional} applies per attempt
 * (no self-invocation). Never throws: every failure is recorded on the row
 * with a backoff for the retry scheduler.
 */
@Slf4j
@Component
public class NotificationDispatcher {

    public static final int MAX_ATTEMPTS = 5;

    private final NotificationRepository notifications;
    private final UserContactClient contacts;
    private final TemplateRenderer renderer;
    private final ObjectMapper objectMapper;
    private final Map<String, NotificationSender> sendersByChannel;

    public NotificationDispatcher(NotificationRepository notifications, UserContactClient contacts,
                                  TemplateRenderer renderer, ObjectMapper objectMapper, List<NotificationSender> senders) {
        this.notifications = notifications;
        this.contacts = contacts;
        this.renderer = renderer;
        this.objectMapper = objectMapper;
        this.sendersByChannel = senders.stream().collect(Collectors.toMap(NotificationSender::channel, Function.identity()));
    }

    @Transactional
    public void deliver(Long notificationId) {
        Notification n = notifications.findById(notificationId).orElse(null);
        if (n == null || n.getStatus() == NotificationStatus.SENT) {
            return;
        }
        n.setAttempts(n.getAttempts() + 1);
        try {
            NotificationSender sender = sendersByChannel.get(n.getChannel());
            if (sender == null) {
                throw new IllegalStateException("Unsupported channel: " + n.getChannel());
            }

            String firstName = null;
            if (n.getRecipient() == null) {
                if (n.getUserId() == null) {
                    throw new IllegalStateException("No recipient and no userId to resolve one from");
                }
                Optional<UserContact> contact = contacts.find(n.getUserId());
                if (contact.isEmpty()) {
                    throw new IllegalStateException("Could not resolve contact for userId " + n.getUserId());
                }
                String recipient = sender.recipientFor(contact.get());
                if (recipient == null || recipient.isBlank()) {
                    throw new IllegalStateException("User " + n.getUserId() + " has no " + n.getChannel() + " address");
                }
                n.setRecipient(recipient);
                firstName = contact.get().firstName();
            }

            RenderedMessage message = renderer.render(n.getTemplateKey(), params(n), firstName);
            n.setSubject(message.subject());
            sender.send(n.getRecipient(), message);

            n.setStatus(NotificationStatus.SENT);
            n.setSentAt(LocalDateTime.now());
            n.setLastError(null);
            n.setNextAttemptAt(null);
            log.info("Notification {} sent: template={}, channel={}", n.getId(), n.getTemplateKey(), n.getChannel());

        } catch (Exception ex) {
            String error = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            n.setLastError(error.length() > 500 ? error.substring(0, 500) : error);
            if (n.getAttempts() >= MAX_ATTEMPTS) {
                n.setStatus(NotificationStatus.ABANDONED);
                n.setNextAttemptAt(null);
                log.error("Notification {} abandoned after {} attempts: {}", n.getId(), n.getAttempts(), error);
            } else {
                n.setStatus(NotificationStatus.FAILED);
                // Exponential backoff: 1, 2, 4, 8 minutes.
                n.setNextAttemptAt(LocalDateTime.now().plusMinutes(1L << (n.getAttempts() - 1)));
                log.warn("Notification {} attempt {} failed, retry at {}: {}", n.getId(), n.getAttempts(), n.getNextAttemptAt(), error);
            }
        }
    }

    private Map<String, String> params(Notification n) {
        if (n.getParamsJson() == null) return Map.of();
        try {
            return objectMapper.readValue(n.getParamsJson(), new TypeReference<Map<String, String>>() {
            });
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
