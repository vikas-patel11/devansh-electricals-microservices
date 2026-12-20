package com.devanshelectricals.order.client;

import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.Optional;

/**
 * Order Service re-fetches each line's price/GST/status directly from
 * Product Service at checkout — it does not trust Cart Service's cached
 * prices for the money that ends up on an invoice. This is the moment
 * "current product information" (price, active status) is captured into
 * the immutable OrderItem snapshot.
 */
@Slf4j
@Component
public class ProductServiceClient {

    private final WebClient webClient;

    public ProductServiceClient(WebClient.Builder webClientBuilder, @Value("${product-service.base-url}") String baseUrl) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    /** Empty = variant not found or Product Service unreachable; the caller decides how to fail the checkout. */
    public Optional<VariantSnapshot> getVariant(Long variantId) {
        try {
            ApiResponse<VariantSnapshot> response = webClient.get()
                    .uri("/api/products/variants/{id}", variantId)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<VariantSnapshot>>() {
                    })
                    .block(Duration.ofSeconds(5));
            return Optional.ofNullable(response).map(ApiResponse::getData);
        } catch (WebClientResponseException.NotFound ex) {
            return Optional.empty();
        } catch (Exception ex) {
            log.error("Product Service call failed for variantId={}", variantId, ex);
            return Optional.empty();
        }
    }
}
