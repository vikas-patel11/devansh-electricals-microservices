package com.devanshelectricals.product.event;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.kafka.event.ProductCatalogEvent;
import com.devanshelectricals.product.entity.ProductVariant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProductEventPublisher {

    private final KafkaTemplate<String, ProductCatalogEvent> kafkaTemplate;

    /**
     * Publishes the catalog event AFTER the surrounding DB transaction commits,
     * so downstream consumers (search, cart, inventory) never receive an event
     * for a change that was rolled back.
     */
    public void publish(String eventType, ProductVariant variant) {
        var product = variant.getProduct();
        BigDecimal sellingPrice = variant.getDiscountPrice() != null ? variant.getDiscountPrice() : variant.getPrice();
        ProductCatalogEvent event = ProductCatalogEvent.of(eventType, product.getId(), variant.getId(),
                variant.getSku(), product.getName(), variant.getPrice(),
                variant.getBrand() != null ? variant.getBrand().getName() : null,
                product.getCategory() != null ? product.getCategory().getName() : null,
                variantLabel(variant),
                sellingPrice,
                variant.getGstPercentage());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send(event);
                }
            });
        } else {
            send(event);
        }
    }

    /** "1.5 sq mm · Red · 90 m coil" style label from whichever descriptors the variant has. */
    private static String variantLabel(ProductVariant v) {
        String label = Stream.of(v.getSize(), v.getColor(), v.getUnit())
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" · "));
        return label.isEmpty() ? null : label;
    }

    private void send(ProductCatalogEvent event) {
        kafkaTemplate.send(AppConstants.TOPIC_PRODUCT_CATALOG_EVENTS, String.valueOf(event.variantId()), event)
                .whenComplete((result, error) -> {
                    if (error != null) {
                        log.error("Could not publish catalog event {} for variant {}", event.eventType(), event.variantId(), error);
                    } else {
                        log.debug("Published catalog event {} for variant {}", event.eventType(), event.variantId());
                    }
                });
    }
}
