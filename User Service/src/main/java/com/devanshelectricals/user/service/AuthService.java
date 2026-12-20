package com.devanshelectricals.user.service;

import com.devanshelectricals.user.dto.request.ForgotPasswordRequest;
import com.devanshelectricals.user.dto.request.LoginRequest;
import com.devanshelectricals.user.dto.request.RegisterRequest;
import com.devanshelectricals.user.dto.request.ResetPasswordRequest;
import com.devanshelectricals.user.dto.response.AuthResponse;

public interface AuthService {
    String register(RegisterRequest request);

    /** Email-verification-link click; was previously declared on a separate EmailService interface. */
    String verifyEmail(String token);

    /** Re-issues a fresh verification link for an unverified account. */
    String resendVerificationEmail(String email);

    AuthResponse login(LoginRequest request);

    AuthResponse refreshToken(String refreshToken);

    /**
     * Revokes the refresh token in the database and, when an access token is
     * supplied (the caller's current Bearer token), blacklists it in Redis so it
     * cannot be used again before its natural expiry.
     */
    void logout(String refreshToken, String accessToken);

    void saveRefreshToken(String tokenValue, Long userId);

    String forgotPassword(ForgotPasswordRequest request);

    String resetPassword(ResetPasswordRequest request);
}
