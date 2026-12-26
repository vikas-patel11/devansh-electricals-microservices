package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiError;
import com.devanshelectricals.common.response.ApiResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Client mistakes the shared GlobalExceptionHandler would report as 500:
 * unreadable JSON / unknown enum values, bad query params, and two people
 * editing the same invoice or lease at once.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "com.devanshelectricals.rental")
public class RentalExceptionHandler {

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, ConstraintViolationException.class})
    public ResponseEntity<ApiResponse<?>> badInput(Exception ex) {
        log.debug("Bad rental request: {}", ex.getMessage());
        String details = ex instanceof MethodArgumentTypeMismatchException m
                ? "Invalid value for '" + m.getName() + "'"
                : ex instanceof ConstraintViolationException c ? c.getMessage() : "The request body is missing or has an invalid value";
        return ResponseEntity.badRequest().body(ApiResponse.error("Bad request",
                ApiError.builder().statusCode(400).errorCode("BAD_REQUEST").details(details).build()));
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    public ResponseEntity<ApiResponse<?>> conflict(Exception ex) {
        log.warn("Rental write conflict: {}", ex.getMessage());
        return ResponseEntity.status(409).body(ApiResponse.error("Conflict",
                ApiError.builder().statusCode(409).errorCode("CONFLICT")
                        .details("This record was changed at the same time by someone else. Refresh and try again.").build()));
    }
}
