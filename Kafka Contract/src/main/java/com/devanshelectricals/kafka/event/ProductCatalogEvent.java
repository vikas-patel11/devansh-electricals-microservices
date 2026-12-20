package com.devanshelectricals.kafka.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Immutable cross-service contract. Consumers must tolerate new nullable fields.
 * {@code eventId} is what every idempotent consumer (Inventory Service's
 * {@code ProcessedEvent} ledger, for one) dedupes on — it is unique per publish,
 * including republishes of the "same" logical change.
 *
 * <p>The descriptive fields after {@code price} (brand, category, model label,
 * selling price, GST) feed Inventory Service's sales reports and counter
 * billing. They are null on events published before they were added.
 */
public record ProductCatalogEvent(
        UUID eventId,
        String eventType,
        Long productId,
        Long variantId,
        String sku,
        String productName,
        BigDecimal price,
        String correlationId,
        Instant occurredAt,
        String brandName,
        String categoryName,
        /** Human label for the variant/model, e.g. "1.5 sq mm · Red". */
        String variantLabel,
        /** Effective price per unit before GST (discount price if set, else price). */
        BigDecimal sellingPrice,
        BigDecimal gstPercentage
) {
    public static ProductCatalogEvent of(String eventType, Long productId, Long variantId,
                                          String sku, String productName, BigDecimal price) {
        return of(eventType, productId, variantId, sku, productName, price, null, null, null, null, null);
    }

    public static ProductCatalogEvent of(String eventType, Long productId, Long variantId,
                                          String sku, String productName, BigDecimal price,
                                          String brandName, String categoryName, String variantLabel,
                                          BigDecimal sellingPrice, BigDecimal gstPercentage) {
        return new ProductCatalogEvent(UUID.randomUUID(), eventType, productId, variantId,
                sku, productName, price, null, Instant.now(),
                brandName, categoryName, variantLabel, sellingPrice, gstPercentage);
    }
}
