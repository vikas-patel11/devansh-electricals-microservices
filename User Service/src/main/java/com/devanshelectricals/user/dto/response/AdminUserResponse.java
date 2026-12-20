package com.devanshelectricals.user.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class AdminUserResponse {
    private Long id;
    private String firstName;
    private String lastName;
    private String email;
    private String mobile;
    private String role;
    private boolean emailVerified;
    private boolean enabled;
    private boolean accountDisabled;
    private LocalDateTime createdAt;
}
