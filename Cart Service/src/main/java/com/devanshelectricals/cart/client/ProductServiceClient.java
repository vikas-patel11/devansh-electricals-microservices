package com.devanshelectricals.cart.client;

import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;

/**
 * Cart Service never trusts a cached price for anything that affects money —
 * every add and every cart read re-validates against Product Service. A 404
 * means the variant is genuinely gone (safe to drop from the cart); any other
 * failure (timeout, 5xx, connection refused) means we simply couldn't check
 * right now, which is NOT the same thing and must not silently empty someone's
 * cart.
 */
@Slf4j
@Component
public class ProductServiceClient {

    private final WebClient webClient;

    public ProductServiceClient(WebClient.Builder webClientBuilder,
                                 @Value("${product-service.base-url}") String baseUrl) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    public VariantLookupResult getVariant(Long variantId) {
        try {
            ApiResponse<VariantSnapshot> response = webClient.get()
                    .uri("/api/products/variants/{id}", variantId)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<VariantSnapshot>>() {
                    })
                    .block(Duration.ofSeconds(3));

            if (response == null || response.getData() == null) {
                return VariantLookupResult.unavailable();
            }
            return VariantLookupResult.found(response.getData());

        } catch (WebClientResponseException.NotFound ex) {
            return VariantLookupResult.notFound();
        } catch (Exception ex) {
            log.warn("Product Service unreachable while validating variantId={}: {}", variantId, ex.getMessage());
            return VariantLookupResult.unavailable();
        }
    }
}
