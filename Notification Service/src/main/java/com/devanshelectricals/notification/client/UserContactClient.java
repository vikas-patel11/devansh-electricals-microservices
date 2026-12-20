package com.devanshelectricals.notification.client;

import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.Optional;

/** Calls User Service's internal (non-gateway, API-key-gated) contact endpoint. */
@Slf4j
@Component
public class UserContactClient {

    private final WebClient webClient;
    private final String apiKey;

    public UserContactClient(WebClient.Builder builder,
                             @Value("${user-service.base-url}") String baseUrl,
                             @Value("${internal.api-key}") String apiKey) {
        this.webClient = builder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
    }

    /** Empty when User Service is unreachable or the user doesn't exist — the caller schedules a retry. */
    public Optional<UserContact> find(Long userId) {
        try {
            ApiResponse<UserContact> response = webClient.get()
                    .uri("/internal/users/{id}/contact", userId)
                    .header("X-Internal-Api-Key", apiKey)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<UserContact>>() {
                    })
                    .block(Duration.ofSeconds(5));
            return Optional.ofNullable(response).map(ApiResponse::getData);
        } catch (Exception ex) {
            log.warn("Could not resolve contact for userId={}: {}", userId, ex.getMessage());
            return Optional.empty();
        }
    }
}
