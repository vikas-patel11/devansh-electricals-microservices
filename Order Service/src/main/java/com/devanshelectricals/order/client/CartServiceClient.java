package com.devanshelectricals.order.client;

import com.devanshelectricals.common.exception.ServiceUnavailableException;
import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;

/**
 * Forwards the caller's own Bearer token to Cart Service — "whose cart" is
 * decided by Cart Service re-verifying that same token, exactly as if the
 * customer had called it directly. Order Service never asks for a customer id
 * as a parameter.
 */
@Slf4j
@Component
public class CartServiceClient {

    private final WebClient webClient;

    public CartServiceClient(WebClient.Builder webClientBuilder, @Value("${cart-service.base-url}") String baseUrl) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    public CartSnapshot getCurrentCart(String bearerToken) {
        try {
            ApiResponse<CartSnapshot> response = webClient.get()
                    .uri("/api/cart")
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<CartSnapshot>>() {
                    })
                    .block(Duration.ofSeconds(5));

            if (response == null || response.getData() == null) {
                throw new ServiceUnavailableException("Could not read your cart right now. Please try again.");
            }
            return response.getData();
        } catch (ServiceUnavailableException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Cart Service call failed during checkout", ex);
            throw new ServiceUnavailableException("Could not read your cart right now. Please try again.");
        }
    }

    /** Best-effort — a failure here must never fail or roll back an order that was already created. */
    public void clearCart(String bearerToken) {
        try {
            webClient.delete()
                    .uri("/api/cart")
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .toBodilessEntity()
                    .block(Duration.ofSeconds(5));
        } catch (Exception ex) {
            log.warn("Could not clear cart after checkout (non-fatal): {}", ex.getMessage());
        }
    }
}
