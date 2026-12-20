package com.devanshelectricals.payment.repository;

import com.devanshelectricals.payment.entity.ProcessedWebhook;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProcessedWebhookRepository extends JpaRepository<ProcessedWebhook, Long> {
    boolean existsByProviderEventId(String providerEventId);
}
