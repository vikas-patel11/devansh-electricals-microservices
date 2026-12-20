package com.devanshelectricals.notification.service.impl;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.kafka.event.NotificationRequestedEvent;
import com.devanshelectricals.notification.dto.NotificationResponse;
import com.devanshelectricals.notification.entity.Notification;
import com.devanshelectricals.notification.entity.NotificationStatus;
import com.devanshelectricals.notification.repository.NotificationRepository;
import com.devanshelectricals.notification.service.NotificationDispatcher;
import com.devanshelectricals.notification.service.NotificationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notifications;
    private final NotificationDispatcher dispatcher;
    private final ObjectMapper objectMapper;

    @Override
    public void accept(NotificationRequestedEvent event) {
        String eventId = event.eventId().toString();
        if (notifications.existsByEventId(eventId)) {
            log.debug("Duplicate notification request ignored: eventId={}", eventId);
            return;
        }
        Notification saved;
        try {
            saved = notifications.save(Notification.builder()
                    .eventId(eventId)
                    .userId(event.userId())
                    .recipient(event.recipientEmail())
                    .channel(event.channel() != null ? event.channel() : "EMAIL")
                    .templateKey(event.templateKey())
                    .paramsJson(event.params() != null ? objectMapper.writeValueAsString(event.params()) : null)
                    .correlationId(event.correlationId())
                    .status(NotificationStatus.PENDING)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            log.debug("Concurrent duplicate notification request ignored: eventId={}", eventId);
            return;
        } catch (Exception ex) {
            log.error("Could not store notification request eventId={}", eventId, ex);
            return;
        }
        dispatcher.deliver(saved.getId());
    }

    /** Retries FAILED notifications whose backoff has elapsed. */
    @Scheduled(fixedDelay = 60_000, initialDelay = 30_000)
    public void retryDue() {
        var due = notifications.findTop50ByStatusAndNextAttemptAtLessThanEqualOrderByNextAttemptAtAsc(
                NotificationStatus.FAILED, LocalDateTime.now());
        if (!due.isEmpty()) {
            log.info("Retrying {} failed notification(s)", due.size());
        }
        due.forEach(n -> dispatcher.deliver(n.getId()));
    }

    @Override
    public PagedResponse<NotificationResponse> listForUser(Long userId, int page, int size) {
        return paged(notifications.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size)));
    }

    @Override
    public PagedResponse<NotificationResponse> listAll(String status, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        if (status == null || status.isBlank()) {
            return paged(notifications.findAllByOrderByCreatedAtDesc(pageable));
        }
        try {
            return paged(notifications.findByStatusOrderByCreatedAtDesc(NotificationStatus.valueOf(status.toUpperCase()), pageable));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unknown notification status: " + status);
        }
    }

    @Override
    public NotificationResponse retryNow(Long notificationId) {
        Notification n = notifications.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification", "id", notificationId));
        if (n.getStatus() == NotificationStatus.SENT) {
            throw new BadRequestException("Notification was already sent");
        }
        if (n.getStatus() == NotificationStatus.ABANDONED) {
            // Manual retry gets a fresh budget.
            n.setAttempts(0);
            n.setStatus(NotificationStatus.FAILED);
            notifications.save(n);
        }
        dispatcher.deliver(notificationId);
        return toResponse(notifications.findById(notificationId).orElseThrow());
    }

    private PagedResponse<NotificationResponse> paged(Page<Notification> page) {
        return PagedResponse.<NotificationResponse>builder()
                .content(page.getContent().stream().map(this::toResponse).toList())
                .pageNo(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    private NotificationResponse toResponse(Notification n) {
        return NotificationResponse.builder()
                .id(n.getId())
                .userId(n.getUserId())
                .channel(n.getChannel())
                .templateKey(n.getTemplateKey())
                .subject(n.getSubject())
                .recipient(n.getRecipient())
                .status(n.getStatus().name())
                .attempts(n.getAttempts())
                .lastError(n.getLastError())
                .nextAttemptAt(n.getNextAttemptAt())
                .sentAt(n.getSentAt())
                .createdAt(n.getCreatedAt())
                .build();
    }
}
