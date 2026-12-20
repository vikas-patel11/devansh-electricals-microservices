package com.devanshelectricals.user.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    /**
     * Can be either:
     *  - Email address  → "vikas@gmail.com"
     *  - Mobile number  → "9876543210"
     */
    @NotBlank(message = "Email or mobile number is required")
    private String identifier;

    @NotBlank(message = "Password is required")
    private String password;
}
