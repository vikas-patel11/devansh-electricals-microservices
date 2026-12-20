package com.devanshelectricals.user.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.user.dto.response.AdminUserResponse;
import com.devanshelectricals.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/**
 * Admin-only user management. Gated at the security-filter level by
 * {@code /api/admin/**} → ROLE_ADMIN (see SecurityConfig).
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
@Tag(name = "Admin — Users", description = "Administrator user management endpoints")
@SecurityRequirement(name = "Bearer")
public class AdminUserController {

    private final UserService userService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List all users")
    public ApiResponse<PagedResponse<AdminUserResponse>> list(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Users fetched", userService.listUsers(page, size));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get a user by id")
    public ApiResponse<AdminUserResponse> get(@PathVariable Long id) {
        return ApiResponse.success("User fetched", userService.getUserById(id));
    }

    @PatchMapping(value = "/{id}/disable", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Suspend a user account (revokes active sessions)")
    public ApiResponse<AdminUserResponse> disable(@PathVariable Long id) {
        log.info("Admin disabling account: id={}", id);
        return ApiResponse.success("Account disabled", userService.setAccountDisabled(id, true));
    }

    @PatchMapping(value = "/{id}/enable", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Re-enable a suspended user account")
    public ApiResponse<AdminUserResponse> enable(@PathVariable Long id) {
        log.info("Admin re-enabling account: id={}", id);
        return ApiResponse.success("Account enabled", userService.setAccountDisabled(id, false));
    }
}
