package com.devanshelectricals.user.controller;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.user.dto.request.ForgotPasswordRequest;
import com.devanshelectricals.user.dto.request.LoginRequest;
import com.devanshelectricals.user.dto.request.RefreshTokenRequest;
import com.devanshelectricals.user.dto.request.RegisterRequest;
import com.devanshelectricals.user.dto.request.ResetPasswordRequest;
import com.devanshelectricals.user.dto.response.AuthResponse;
import com.devanshelectricals.user.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Authentication", description = "User authentication endpoints")
public class AuthController {

    private final AuthService authService;

    // ─── Register ───────────────────────────────────────────────────────────────
    @PostMapping(value = "/register", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "User registration")
    public ResponseEntity<ApiResponse<String>> register(@Valid @RequestBody RegisterRequest request) {
        log.info("Register request for email: {}", request.getEmail());
        String message = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(message));
    }

    // ─── Verify Email ────────────────────────────────────────────────────────────
    @GetMapping(value = "/verify-email", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Verify email and auto-login")
    public ResponseEntity<ApiResponse<String>> verifyEmail(@RequestParam String token) {
        log.info("Email verification attempt with token");
        String message = authService.verifyEmail(token);
        return ResponseEntity.ok(ApiResponse.success(message));
    }

    // ─── Resend Verification Email ───────────────────────────────────────────────
    @PostMapping(value = "/resend-verification", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Resend the email verification link")
    public ResponseEntity<ApiResponse<String>> resendVerification(@RequestParam @NotBlank @Email String email) {
        log.info("Resend verification email for: {}", email);
        String message = authService.resendVerificationEmail(email);
        return ResponseEntity.ok(ApiResponse.success(message));
    }

    // ─── Login ───────────────────────────────────────────────────────────────────
    @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "User login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
        log.info("Login request for identifier: {}", request.getIdentifier());
        AuthResponse authResponse = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success("Login successful", authResponse));
    }

    // ─── Refresh Token ────────────────────────────────────────────────────────────
    @PostMapping("/refresh")
    @Operation(summary = "Refresh access token using the refresh token")
    public ResponseEntity<ApiResponse<AuthResponse>> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        log.info("Token refresh request");
        AuthResponse authResponse = authService.refreshToken(request.getRefreshToken());
        return ResponseEntity.ok(ApiResponse.success("Token refreshed successfully", authResponse));
    }

    // ─── Logout ──────────────────────────────────────────────────────────────────
    @PostMapping("/logout")
    @Operation(summary = "Logout — revokes the refresh token and blacklists the current access token", security = @SecurityRequirement(name = "Bearer"))
    public ResponseEntity<ApiResponse<String>> logout(@RequestBody RefreshTokenRequest request, HttpServletRequest httpRequest) {
        log.info("Logout request");
        String accessToken = extractAccessToken(httpRequest);
        authService.logout(request.getRefreshToken(), accessToken);
        return ResponseEntity.ok(ApiResponse.success("Logged out successfully"));
    }

    // ─── Forgot Password ─────────────────────────────────────────────────────────
    @PostMapping(value = "/forgot-password", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Request a password reset OTP by email")
    public ResponseEntity<ApiResponse<String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        log.info("Forgot password request for: {}", request.getEmail());
        String message = authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(message));
    }

    // ─── Reset Password ──────────────────────────────────────────────────────────
    @PostMapping(value = "/reset-password", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Reset password using the OTP sent by email")
    public ResponseEntity<ApiResponse<String>> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        log.info("Reset password request for: {}", request.getEmail());
        String message = authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success(message));
    }

    private String extractAccessToken(HttpServletRequest request) {
        String header = request.getHeader(AppConstants.HEADER_AUTH);
        if (header != null && header.startsWith(AppConstants.TOKEN_PREFIX)) {
            return header.substring(AppConstants.TOKEN_PREFIX.length());
        }
        return null;
    }
}
