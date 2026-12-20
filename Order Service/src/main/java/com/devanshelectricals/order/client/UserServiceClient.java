package com.devanshelectricals.order.client;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;

/**
 * Forwards the caller's own Bearer token to User Service's address endpoint —
 * User Service already enforces that the address belongs to the token's
 * owner, so Order Service never has to re-implement that check. A 404 here
 * means either the id doesn't exist or (indistinguishably, by design) it
 * belongs to someone else.
 */
@Slf4j
@Component
public class UserServiceClient {

    private final WebClient webClient;

    public UserServiceClient(WebClient.Builder webClientBuilder, @Value("${user-service.base-url}") String baseUrl) {
        this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    }

    public AddressSnapshotDto getAddress(Long addressId, String bearerToken) {
        try {
            ApiResponse<AddressSnapshotDto> response = webClient.get()
                    .uri("/api/users/addresses/{id}", addressId)
                    .header(HttpHeaders.AUTHORIZATION, bearerToken)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<ApiResponse<AddressSnapshotDto>>() {
                    })
                    .block(Duration.ofSeconds(5));
            if (response == null || response.getData() == null) {
                throw new BadRequestException("Delivery address not found: " + addressId);
            }
            return response.getData();
        } catch (WebClientResponseException.NotFound ex) {
            throw new BadRequestException("Delivery address not found: " + addressId);
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("User Service call failed for addressId={}", addressId, ex);
            throw new BadRequestException("Could not verify the delivery address right now. Please try again.");
        }
    }
}
