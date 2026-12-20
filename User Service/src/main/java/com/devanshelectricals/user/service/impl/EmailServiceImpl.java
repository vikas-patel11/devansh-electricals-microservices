package com.devanshelectricals.user.service.impl;

import com.devanshelectricals.user.service.EmailService;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailServiceImpl implements EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username}")
    private String fromEmail;

    @Value("${app.base-url}")
    private String baseUrl;

    /**
     * Sends an HTML email verification link to the user.
     * @Async — email is sent in background thread, register API returns instantly
     */
    @Async
    @Override
    public void sendVerificationEmail(String toEmail, String firstName, String verificationToken) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Devansh Electricals");
            helper.setTo(toEmail);
            helper.setSubject("✅ Verify Your Email — Devansh Electricals");

            String verificationLink = baseUrl + "/api/auth/verify-email?token=" + verificationToken;

            String htmlContent = buildEmailHtml(firstName, verificationLink);
            helper.setText(htmlContent, true); // true = isHtml

            mailSender.send(message);
            log.info("Verification email sent to: {}", toEmail);

        } catch (Exception e) {
            log.error("Failed to send verification email to {}: {}", toEmail, e.getMessage());
        }
    }

    /**
     * Sends a "Welcome" confirmation email after successful verification.
     */
    @Async
    @Override
    public void sendWelcomeEmail(String toEmail, String firstName) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Devansh Electricals");
            helper.setTo(toEmail);
            helper.setSubject("🎉 Welcome to Devansh Electricals!");

            String htmlContent = """
                    <html>
                      <body style="font-family: Arial, sans-serif; max-width: 600px; margin: auto;">
                        <div style="background:#1a73e8;padding:20px;text-align:center;">
                          <h1 style="color:white;margin:0;">Devansh Electricals</h1>
                        </div>
                        <div style="padding:30px;">
                          <h2>Welcome, %s! 🎉</h2>
                          <p>Your email has been verified successfully.</p>
                          <p>You can now log in and start exploring our wide range of electrical components.</p>
                          <p>Happy Shopping! ⚡</p>
                        </div>
                      </body>
                    </html>
                    """.formatted(firstName);

            helper.setText(htmlContent, true);
            mailSender.send(message);
            log.info("Welcome email sent to: {}", toEmail);

        } catch (Exception e) {
            log.error("Failed to send welcome email to {}: {}", toEmail, e.getMessage());
        }
    }

    /**
     * Sends the one-time password used to reset a forgotten password.
     * The OTP itself lives only in Redis with a short TTL — this email is the
     * only place it is ever transmitted in full.
     */
    @Async
    @Override
    public void sendPasswordResetEmail(String toEmail, String firstName, String otp) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail, "Devansh Electricals");
            helper.setTo(toEmail);
            helper.setSubject("🔐 Password Reset Code — Devansh Electricals");

            String htmlContent = """
                    <html>
                      <body style="font-family: Arial, sans-serif; max-width: 600px; margin: auto; color: #333;">
                        <div style="background:#1a73e8;padding:24px;text-align:center;border-radius:8px 8px 0 0;">
                          <h1 style="color:white;margin:0;">⚡ Devansh Electricals</h1>
                        </div>
                        <div style="padding:32px;border:1px solid #e0e0e0;border-top:none;border-radius:0 0 8px 8px;">
                          <h2 style="color:#1a73e8;">Hello, %s!</h2>
                          <p>We received a request to reset your password. Use the code below to continue:</p>
                          <div style="text-align:center;margin:28px 0;">
                            <span style="display:inline-block;background:#f1f5f9;padding:16px 32px;border-radius:8px;
                                         font-size:28px;font-weight:bold;letter-spacing:6px;color:#1a73e8;">%s</span>
                          </div>
                          <p style="color:#666;font-size:13px;">This code expires in <strong>10 minutes</strong>.</p>
                          <p style="color:#666;font-size:13px;">If you did not request a password reset, you can safely ignore this email — your password will not change.</p>
                        </div>
                      </body>
                    </html>
                    """.formatted(firstName, otp);

            helper.setText(htmlContent, true);
            mailSender.send(message);
            log.info("Password reset OTP email sent to: {}", toEmail);

        } catch (Exception e) {
            log.error("Failed to send password reset email to {}: {}", toEmail, e.getMessage());
        }
    }

    // ─── Private HTML Builder ───────────────────────────────────────────────────

    private String buildEmailHtml(String firstName, String verificationLink) {
        return """
                <html>
                  <body style="font-family: Arial, sans-serif; max-width: 600px; margin: auto; color: #333;">

                    <!-- Header -->
                    <div style="background: #1a73e8; padding: 24px; text-align: center; border-radius: 8px 8px 0 0;">
                      <h1 style="color: white; margin: 0;">⚡ Devansh Electricals</h1>
                    </div>

                    <!-- Body -->
                    <div style="padding: 32px; border: 1px solid #e0e0e0; border-top: none; border-radius: 0 0 8px 8px;">
                      <h2 style="color: #1a73e8;">Hello, %s! 👋</h2>
                      <p>Thank you for registering with <strong>Devansh Electricals</strong>.</p>
                      <p>Please verify your email address by clicking the button below:</p>

                      <!-- CTA Button -->
                      <div style="text-align: center; margin: 32px 0;">
                        <a href="%s"
                           style="background: #1a73e8; color: white; padding: 14px 32px;
                                  text-decoration: none; border-radius: 6px; font-size: 16px;
                                  font-weight: bold; display: inline-block;">
                          ✅ Verify My Email
                        </a>
                      </div>

                      <p style="color: #666; font-size: 13px;">
                        This link will expire in <strong>24 hours</strong>.
                      </p>
                      <p style="color: #666; font-size: 13px;">
                        If you did not create an account, please ignore this email.
                      </p>

                      <!-- Link fallback -->
                      <hr style="border: none; border-top: 1px solid #eee; margin: 24px 0;">
                      <p style="font-size: 12px; color: #999;">
                        If the button doesn't work, copy and paste this link:<br>
                        <a href="%s" style="color: #1a73e8;">%s</a>
                      </p>
                    </div>

                  </body>
                </html>
                """.formatted(firstName, verificationLink, verificationLink, verificationLink);
    }
}
