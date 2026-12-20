package com.devanshelectricals.inventory.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.ProductCatalogEvent;
import com.devanshelectricals.inventory.service.InventoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes Product Service's catalog events to keep an inventory row tracking
 * every sellable variant, without Inventory Service ever querying Product
 * Service's database directly (each service owns its own data).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProductCatalogEventListener {

    private static final String CREATED = "PRODUCT_VARIANT_CREATED";
    private static final String UPDATED = "PRODUCT_VARIANT_UPDATED";
    private static final String DEACTIVATED = "PRODUCT_VARIANT_DEACTIVATED";

    private final InventoryService inventoryService;
    private final IdempotencyGuard idempotencyGuard;
    private final ObjectMapper objectMapper;

    @KafkaListener(topics = AppConstants.TOPIC_PRODUCT_CATALOG_EVENTS, groupId = "inventory-service")
    public void onProductCatalogEvent(String payload) {
        ProductCatalogEvent event;
        try {
            event = objectMapper.readValue(payload, ProductCatalogEvent.class);
        } catch (Exception ex) {
            log.error("Could not deserialize ProductCatalogEvent, dropping message: {}", payload, ex);
            return;
        }

        String eventId = event.eventId() != null ? event.eventId().toString() : event.eventType() + ":" + event.variantId();
        if (!idempotencyGuard.tryMark(eventId, event.eventType())) {
            return;
        }

        switch (event.eventType()) {
            case CREATED, UPDATED -> inventoryService.ensureTracked(event);
            case DEACTIVATED -> {
                // Defensive: ensure a row exists even if _CREATED was somehow never
                // consumed for this variant, so markActive always has something to flip.
                inventoryService.ensureTracked(event);
                inventoryService.markActive(event.variantId(), false);
            }
            default -> log.warn("Unrecognized product catalog event type: {}", event.eventType());
        }
    }
}
