package com.devanshelectricals.user.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.user.dto.request.ChangePasswordRequest;
import com.devanshelectricals.user.dto.request.UpdateProfileRequest;
import com.devanshelectricals.user.dto.response.UserProfileResponse;
import com.devanshelectricals.user.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
@Tag(name = "User Profile", description = "User profile management endpoints")
public class UserController {

    private final UserService userService;

    // ─── Get Profile ─────────────────────────────────────────────────────────────

    @GetMapping(value = "/profile",produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get current user profile", security = @SecurityRequirement(name = "Bearer"))
    public ResponseEntity<ApiResponse<UserProfileResponse>> getProfile(@AuthenticationPrincipal UserDetails userDetails) {

        log.debug("Fetching profile for: {}", userDetails.getUsername());
        UserProfileResponse profile = userService.getUserProfile(userDetails.getUsername());
        return ResponseEntity.ok(ApiResponse.success("Profile fetched successfully", profile));
    }

    // ─── Update Profile ───────────────────────────────────────────────────────────

    @PutMapping(value = "/profile",consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update user profile", security = @SecurityRequirement(name = "Bearer"))
    public ResponseEntity<ApiResponse<UserProfileResponse>> updateProfile(
            @AuthenticationPrincipal UserDetails userDetails,
            @Valid @RequestBody UpdateProfileRequest request) {

        log.info("Updating profile for: {}", userDetails.getUsername());
        UserProfileResponse updated = userService.updateProfile(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Profile updated successfully", updated));
    }

    // ─── Change Password ──────────────────────────────────────────────────────────

    @PostMapping("/change-password")
    @Operation(summary = "Change user password", security = @SecurityRequirement(name = "Bearer"))
    public ResponseEntity<ApiResponse<String>> changePassword(@AuthenticationPrincipal UserDetails userDetails, @Valid @RequestBody ChangePasswordRequest request) {

        log.info("Password change request for: {}", userDetails.getUsername());
        userService.changePassword(userDetails.getUsername(), request);
        return ResponseEntity.ok(ApiResponse.success("Password changed successfully"));
    }
}
