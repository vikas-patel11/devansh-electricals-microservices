package com.devanshelectricals.order.client;

import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;

/**
 * Pre-checks stock at checkout so a customer is told "out of stock" before
 * paying, instead of after. This is a fast, friendly guard only; the real
 * all-or-nothing guarantee is still Inventory Service's atomic reservation
 * in the order saga.
 */
@Slf4j
@Component
public class InventoryServiceClient {

    /** Outcome of a stock lookup. */
    public record Stock(Status status, int available) {
        public enum Status { OK, NOT_TRACKED, UNAVAILABLE }
    }

    private record InventorySnapshot(Integer availableQuantity, Boolean active) {
    }

    private final WebClient webClient;

    public InventoryServiceClient(WebClient.Builder webClientBuilder, @Value("${inventory-service.base-url}") String baseUrl) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    public Stock available(Long variantId) {
        try {
            ApiResponse<InventorySnapshot> response = webClient.get()
                    .uri("/api/inventory/{id}", variantId)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<InventorySnapshot>>() {
                    })
                    .block(Duration.ofSeconds(5));
            InventorySnapshot s = response != null ? response.getData() : null;
            if (s == null) return new Stock(Stock.Status.UNAVAILABLE, 0);
            int qty = Boolean.FALSE.equals(s.active()) || s.availableQuantity() == null ? 0 : s.availableQuantity();
            return new Stock(Stock.Status.OK, qty);
        } catch (WebClientResponseException.NotFound ex) {
            return new Stock(Stock.Status.NOT_TRACKED, 0);
        } catch (Exception ex) {
            log.error("Inventory Service call failed for variantId={}", variantId, ex);
            return new Stock(Stock.Status.UNAVAILABLE, 0);
        }
    }
}
