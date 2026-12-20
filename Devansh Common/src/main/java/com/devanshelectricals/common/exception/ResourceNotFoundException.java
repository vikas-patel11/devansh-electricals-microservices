package com.devanshelectricals.common.exception;

public class ResourceNotFoundException extends RuntimeException {

    // e.g. new ResourceNotFoundException("User", "id", 42)
    public ResourceNotFoundException(String resourceName, String field, Object value) {
        super(String.format("%s not found with %s: '%s'", resourceName, field, value));
    }

    // e.g. new ResourceNotFoundException("User not found")
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
