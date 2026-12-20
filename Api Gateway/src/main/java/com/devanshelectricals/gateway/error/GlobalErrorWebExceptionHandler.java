package com.devanshelectricals.gateway.error;

import com.devanshelectricals.common.response.ApiError;
import com.devanshelectricals.common.response.ApiResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

import java.net.ConnectException;
import java.util.concurrent.TimeoutException;

/**
 * Catches whatever the route-matching / proxying layer itself throws
 * (no matching route, connection refused because the target instance is
 * down, a response timeout) and returns the same {@code ApiResponse} JSON
 * shape every service already uses, instead of Spring's default HTML or
 * bare-bones error body.
 * <p>
 * {@code @Order(-2)} runs this before WebFlux's default
 * {@code DefaultErrorWebExceptionHandler} (registered at -1).
 */
@Slf4j
@Component
@Order(-2)
public class GlobalErrorWebExceptionHandler implements WebExceptionHandler {

    private final ObjectMapper objectMapper;

    public GlobalErrorWebExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        HttpStatus status;
        String message;

        if (ex instanceof NotFoundException) {
            status = HttpStatus.NOT_FOUND;
            message = "No route found for this request";
        } else if (ex instanceof TimeoutException) {
            status = HttpStatus.GATEWAY_TIMEOUT;
            message = "Upstream service took too long to respond";
        } else if (ex instanceof ConnectException) {
            status = HttpStatus.SERVICE_UNAVAILABLE;
            message = "Upstream service is unreachable";
        } else if (ex instanceof org.springframework.web.server.ResponseStatusException rse) {
            // Covers NoResourceFoundException (unmatched path → 404), 405, 415, etc.
            status = HttpStatus.resolve(rse.getStatusCode().value()) != null
                    ? HttpStatus.resolve(rse.getStatusCode().value()) : HttpStatus.BAD_REQUEST;
            message = status == HttpStatus.NOT_FOUND ? "No route found for this request" : status.getReasonPhrase();
        } else {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
            message = "Unexpected gateway error";
            log.error("Unhandled gateway error for {} {}", exchange.getRequest().getMethod(), exchange.getRequest().getURI(), ex);
        }

        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);

        ApiError error = ApiError.builder()
                .statusCode(status.value())
                .errorCode(status.name())
                .details(message)
                .build();
        ApiResponse<Object> body = ApiResponse.error(message, error);

        try {
            byte[] bytes = objectMapper.writeValueAsBytes(body);
            DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
            return exchange.getResponse().writeWith(Mono.just(buffer));
        } catch (Exception serializationError) {
            return exchange.getResponse().setComplete();
        }
    }
}
