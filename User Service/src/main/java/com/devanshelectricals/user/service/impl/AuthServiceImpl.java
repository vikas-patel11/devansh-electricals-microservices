package com.devanshelectricals.user.service.impl;

import com.devanshelectricals.common.constants.AppConstants;
import com.devanshelectricals.common.enums.UserRole;
import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.security.TokenBlacklistService;
import com.devanshelectricals.user.dto.request.ForgotPasswordRequest;
import com.devanshelectricals.user.dto.request.LoginRequest;
import com.devanshelectricals.user.dto.request.RegisterRequest;
import com.devanshelectricals.user.dto.request.ResetPasswordRequest;
import com.devanshelectricals.user.dto.response.AuthResponse;
import com.devanshelectricals.user.entity.RefreshToken;
import com.devanshelectricals.user.entity.User;
import com.devanshelectricals.user.repository.RefreshTokenRepository;
import com.devanshelectricals.user.repository.UserRepository;
import com.devanshelectricals.user.security.JwtUtil;
import com.devanshelectricals.user.service.AuthService;
import com.devanshelectricals.user.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Duration OTP_TTL = Duration.ofMinutes(10);
    private static final String OTP_KEY_PREFIX = AppConstants.REDIS_OTP_PREFIX;

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtUtil jwtUtil;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final StringRedisTemplate redisTemplate;
    private final ObjectProvider<TokenBlacklistService> blacklistProvider;

    @Value("${app.email-verification-expiry}")
    private int emailVerificationExpiryHours;

    @Value("${jwt.refresh-token-expiration}")
    private long refreshTokenExpirationMs;

    // ─── Register ───────────────────────────────────────────────────────────────

    @Override
    public String register(RegisterRequest request) {

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ConflictException("Email is already registered: " + request.getEmail());
        }
        if (userRepository.existsByMobile(request.getMobile())) {
            throw new ConflictException("Mobile number is already registered: " + request.getMobile());
        }

        String verificationToken = UUID.randomUUID().toString();

        User user = User.builder()
                .firstName(request.getFirstName())
                .lastName(request.getLastName())
                .email(request.getEmail())
                .mobile(request.getMobile())
                .password(passwordEncoder.encode(request.getPassword()))
                .role(UserRole.CUSTOMER)
                .enabled(false)                  // locked until verified
                .emailVerified(false)
                .emailVerificationToken(verificationToken)
                .emailVerificationTokenExpiry(LocalDateTime.now().plusHours(emailVerificationExpiryHours))
                .build();

        userRepository.save(user);
        log.info("New user registered: {}", request.getEmail());

        emailService.sendVerificationEmail(user.getEmail(), user.getFirstName(), verificationToken);

        return "Registration successful! Please check your email (" + request.getEmail() + ") to verify your account.";
    }

    // ─── Verify Email ────────────────────────────────────────────────────────────

    @Override
    public String verifyEmail(String token) {
        User user = userRepository.findByEmailVerificationToken(token)
                .orElseThrow(() -> new BadRequestException("Invalid or expired verification link."));

        if (user.isEmailVerified()) {
            return "Email is already verified. Please login.";
        }
        if (LocalDateTime.now().isAfter(user.getEmailVerificationTokenExpiry())) {
            throw new BadRequestException("Verification link has expired. Please register again or request a new link.");
        }

        user.setEmailVerified(true);
        user.setEnabled(true);
        user.setEmailVerificationToken(null);
        user.setEmailVerificationTokenExpiry(null);
        userRepository.save(user);

        log.info("Email verified for user: {}", user.getEmail());
        emailService.sendWelcomeEmail(user.getEmail(), user.getFirstName());

        return "Email verified successfully! You can now login.";
    }

    // ─── Resend Verification Email ───────────────────────────────────────────────

    @Override
    public String resendVerificationEmail(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", email));

        if (user.isEmailVerified()) {
            throw new BadRequestException("Email is already verified.");
        }

        String newToken = UUID.randomUUID().toString();
        user.setEmailVerificationToken(newToken);
        user.setEmailVerificationTokenExpiry(LocalDateTime.now().plusHours(emailVerificationExpiryHours));
        userRepository.save(user);

        emailService.sendVerificationEmail(user.getEmail(), user.getFirstName(), newToken);
        log.info("Resent verification email to: {}", email);

        return "Verification email resent to " + email;
    }

    // ─── Login ───────────────────────────────────────────────────────────────────

    @Override
    public AuthResponse login(LoginRequest request) {

        String identifier = request.getIdentifier().trim();

        // Single query against both columns instead of guessing from "@" — the
        // identifier is passed as both arguments; exactly one column can match.
        User user = userRepository.findByEmailOrMobile(identifier, identifier)
                .orElseThrow(() -> new UnauthorizedException("Invalid email/mobile or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new UnauthorizedException("Invalid email/mobile or password");
        }
        if (!user.isEmailVerified()) {
            throw new UnauthorizedException("Email not verified. Please check your inbox and verify your email first.");
        }
        if (!user.isEnabled()) {
            throw new UnauthorizedException("Account is disabled. Please contact support.");
        }
        if (user.isAccountDisabled()) {
            throw new UnauthorizedException("Account has been suspended by an administrator. Please contact support.");
        }

        refreshTokenRepository.deleteByUserId(user.getId());

        String accessToken = jwtUtil.generateAccessToken(user);
        String refreshToken = jwtUtil.generateRefreshToken(user);
        saveRefreshToken(refreshToken, user.getId());

        log.info("User logged in: {} (via {})", user.getEmail(), identifier.contains("@") ? "email" : "mobile");
        return buildAuthResponse(user, accessToken, refreshToken);
    }

    // ─── Refresh Token ───────────────────────────────────────────────────────────

    @Override
    public AuthResponse refreshToken(String refreshToken) {

        RefreshToken storedToken = refreshTokenRepository.findByToken(refreshToken)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        if (storedToken.isRevoked() || storedToken.getExpiryDate().isBefore(LocalDateTime.now())) {
            throw new UnauthorizedException("Refresh token has expired or been revoked. Please login again.");
        }

        User user = userRepository.findById(storedToken.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User", "id", storedToken.getUserId()));

        if (user.isAccountDisabled() || !user.isEnabled()) {
            throw new UnauthorizedException("Account is no longer active.");
        }

        String newAccessToken = jwtUtil.generateAccessToken(user);

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtUtil.getAccessTokenExpiration())
                .userId(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .role(user.getRole().name())
                .build();
    }

    // ─── Logout ──────────────────────────────────────────────────────────────────

    @Override
    public void logout(String refreshToken, String accessToken) {
        refreshTokenRepository.findByToken(refreshToken).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
        });

        if (accessToken != null && !accessToken.isBlank()) {
            TokenBlacklistService blacklist = blacklistProvider.getIfAvailable();
            if (blacklist != null) {
                try {
                    Date expiry = jwtUtil.extractExpiration(accessToken);
                    Duration remaining = Duration.between(LocalDateTime.now(),
                            expiry.toInstant().atZone(java.time.ZoneId.systemDefault()).toLocalDateTime());
                    blacklist.blacklist(accessToken, remaining);
                } catch (Exception ex) {
                    // Token already malformed/expired — nothing to blacklist.
                    log.debug("Access token on logout was not blacklistable: {}", ex.getMessage());
                }
            }
        }

        log.info("User logged out, refresh token revoked{}.", accessToken != null ? " and access token blacklisted" : "");
    }

    // ─── Forgot / Reset Password ──────────────────────────────────────────────────

    @Override
    public String forgotPassword(ForgotPasswordRequest request) {
        // Always return the same message whether or not the email exists, so this
        // endpoint cannot be used to enumerate registered accounts.
        userRepository.findByEmail(request.getEmail()).ifPresent(user -> {
            String otp = generateOtp();
            redisTemplate.opsForValue().set(OTP_KEY_PREFIX + user.getEmail(), otp, OTP_TTL);
            emailService.sendPasswordResetEmail(user.getEmail(), user.getFirstName(), otp);
            log.info("Password reset OTP issued for: {}", user.getEmail());
        });
        return "If an account exists for that email, a password reset code has been sent.";
    }

    @Override
    public String resetPassword(ResetPasswordRequest request) {
        String key = OTP_KEY_PREFIX + request.getEmail();
        String storedOtp = redisTemplate.opsForValue().get(key);

        if (storedOtp == null || !storedOtp.equals(request.getOtp())) {
            throw new BadRequestException("Invalid or expired reset code.");
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResourceNotFoundException("User", "email", request.getEmail()));

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        redisTemplate.delete(key);
        // A password reset invalidates every existing session.
        refreshTokenRepository.deleteByUserId(user.getId());

        log.info("Password reset completed for: {}", user.getEmail());
        return "Password reset successfully. Please login with your new password.";
    }

    // ─── Helpers ─────────────────────────────────────────────────────────────────

    @Override
    public void saveRefreshToken(String tokenValue, Long userId) {
        RefreshToken refreshToken = RefreshToken.builder()
                .token(tokenValue)
                .userId(userId)
                .expiryDate(LocalDateTime.now().plusSeconds(refreshTokenExpirationMs / 1000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshToken);
    }

    private String generateOtp() {
        return String.format("%06d", RANDOM.nextInt(1_000_000));
    }

    private AuthResponse buildAuthResponse(User user, String accessToken, String refreshToken) {
        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(jwtUtil.getAccessTokenExpiration())
                .userId(user.getId())
                .email(user.getEmail())
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .role(user.getRole().name())
                .build();
    }
}
