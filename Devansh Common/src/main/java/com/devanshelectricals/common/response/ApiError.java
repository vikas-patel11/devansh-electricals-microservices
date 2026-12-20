package com.devanshelectricals.common.response;

import lombok.Builder;
import lombok.Data;
import java.util.Map;

@Data
@Builder
public class ApiError {
    private int statusCode;
    private String errorCode;        // e.g., "USER_NOT_FOUND"
    private String details;
    private Map<String, String> validationErrors;  // field-wise errors
}
