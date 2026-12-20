package com.devanshelectricals.notification.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.kafka.event.NotificationRequestedEvent;
import com.devanshelectricals.notification.dto.NotificationResponse;

public interface NotificationService {

    /** Stores the request (deduped by eventId) and attempts delivery once. Never throws. */
    void accept(NotificationRequestedEvent event);

    PagedResponse<NotificationResponse> listForUser(Long userId, int page, int size);

    PagedResponse<NotificationResponse> listAll(String status, int page, int size);

    NotificationResponse retryNow(Long notificationId);
}
