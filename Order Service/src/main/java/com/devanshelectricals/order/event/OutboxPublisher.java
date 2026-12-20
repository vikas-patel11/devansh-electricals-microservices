package com.devanshelectricals.order.event;

import com.devanshelectricals.order.entity.OutboxEvent;
import com.devanshelectricals.order.entity.OutboxStatus;
import com.devanshelectricals.order.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Polls for outbox rows this instance hasn't published yet and hands each one
 * to {@link OutboxEventSender} (a separate bean so its {@code @Transactional}
 * actually takes effect per-event). Runs every 2 seconds, up to 50 rows per
 * pass. Single-instance assumption noted on {@code OutboxEventRepository}.
 */
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private final OutboxEventRepository outboxEventRepository;
    private final OutboxEventSender sender;

    @Scheduled(fixedDelay = 2000)
    public void publishPending() {
        List<OutboxEvent> pending = outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        for (OutboxEvent event : pending) {
            sender.send(event);
        }
    }
}
