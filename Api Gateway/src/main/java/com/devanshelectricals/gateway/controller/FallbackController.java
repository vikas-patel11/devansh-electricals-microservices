package com.devanshelectricals.gateway.controller;

import com.devanshelectricals.common.response.ApiError;
import com.devanshelectricals.common.response.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Reached when a route's circuit breaker is open — the target service is
 * down or has been timing out past its failure threshold. Returns the same
 * consistent JSON shape as every other error instead of a raw connection
 * failure, and reports 503 so clients know to back off and retry.
 */
@RestController
@RequestMapping("/fallback")
public class FallbackController {

    // No HTTP method restriction: the "forward:" filter preserves the original
    // request's method (GET/POST/PUT/PATCH/DELETE), and every method gets the
    // same 503 body here.
    @RequestMapping("/{service}")
    public Mono<ResponseEntity<ApiResponse<Object>>> fallback(@PathVariable String service) {
        String message = "The " + service.replace('-', ' ') + " is temporarily unavailable. Please try again shortly.";
        ApiError error = ApiError.builder()
                .statusCode(HttpStatus.SERVICE_UNAVAILABLE.value())
                .errorCode("SERVICE_UNAVAILABLE")
                .details(message)
                .build();
        return Mono.just(ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(ApiResponse.error(message, error)));
    }
}
