package com.devanshelectricals.common.handler;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiError;
import com.devanshelectricals.common.response.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    // 404 — Resource Not Found
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<?>> handleNotFound(ResourceNotFoundException ex) {
        log.warn("Resource not found: {}", ex.getMessage());
        ApiError error = ApiError.builder()
                .statusCode(404)
                .errorCode("NOT_FOUND")
                .details(ex.getMessage())
                .build();
        return ResponseEntity.status(404)
                .body(ApiResponse.error("Resource not found", error));
    }

    // 400 — Bad Request
    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ApiResponse<?>> handleBadRequest(BadRequestException ex) {
        log.warn("Bad request: {}", ex.getMessage());
        ApiError error = ApiError.builder()
                .statusCode(400)
                .errorCode("BAD_REQUEST")
                .details(ex.getMessage())
                .build();
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Bad request", error));
    }

    // 400 — Validation Errors (@Valid se)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(err -> errors.put(err.getField(), err.getDefaultMessage()));

        ApiError error = ApiError.builder()
                .statusCode(400)
                .errorCode("VALIDATION_ERROR")
                .validationErrors(errors)
                .build();
        return ResponseEntity.badRequest()
                .body(ApiResponse.error("Validation failed", error));
    }

    // 401 — Unauthorized
    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<?>> handleUnauthorized(UnauthorizedException ex) {
        ApiError error = ApiError.builder()
                .statusCode(401)
                .errorCode("UNAUTHORIZED")
                .details(ex.getMessage())
                .build();
        return ResponseEntity.status(401)
                .body(ApiResponse.error("Unauthorized", error));
    }

    // 409 — Conflict
    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ApiResponse<?>> handleConflict(ConflictException ex) {
        log.warn("Conflict: {}", ex.getMessage());
        ApiError error = ApiError.builder()
                .statusCode(409)
                .errorCode("CONFLICT")
                .details(ex.getMessage())
                .build();
        return ResponseEntity.status(409)
                .body(ApiResponse.error("Conflict", error));
    }

    // 500 — Generic
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleGeneric(Exception ex) {
        // Full stack trace stays in the logs; the client only sees a generic message.
        log.error("Unhandled exception", ex);
        ApiError error = ApiError.builder()
                .statusCode(500)
                .errorCode("INTERNAL_ERROR")
                .details("Something went wrong")
                .build();
        return ResponseEntity.status(500)
                .body(ApiResponse.error("Internal server error", error));
    }
}
