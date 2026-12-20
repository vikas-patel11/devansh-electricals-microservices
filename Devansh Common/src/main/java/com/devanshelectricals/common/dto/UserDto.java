package com.devanshelectricals.common.dto;

import com.devanshelectricals.common.enums.UserRole;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserDto {
    private Long id;
    private String name;
    private String email;
    private UserRole role;
}
