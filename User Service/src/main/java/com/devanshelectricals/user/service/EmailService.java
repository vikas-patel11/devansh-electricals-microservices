package com.devanshelectricals.user.service;

/**
 * The actual mail-sending contract, implemented by {@code EmailServiceImpl}.
 * <p>
 * Previously this interface name was taken by {@code verifyEmail}/
 * {@code resendVerificationEmail} — those are auth operations, not mail
 * sending, and have moved onto {@link AuthService} where they belong. This
 * interface now matches what its name says.
 */
public interface EmailService {

    void sendVerificationEmail(String toEmail, String firstName, String verificationToken);

    void sendWelcomeEmail(String toEmail, String firstName);

    void sendPasswordResetEmail(String toEmail, String firstName, String otp);
}
