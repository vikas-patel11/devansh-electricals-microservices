package com.devanshelectricals.notification.sender;

import com.devanshelectricals.notification.client.UserContact;
import com.devanshelectricals.notification.template.RenderedMessage;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailNotificationSender implements NotificationSender {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Override
    public String channel() {
        return "EMAIL";
    }

    @Override
    public String recipientFor(UserContact contact) {
        return contact.email();
    }

    @Override
    public void send(String recipient, RenderedMessage message) throws Exception {
        if (fromEmail == null || fromEmail.isBlank()) {
            // Fail visibly (→ FAILED, retried, shown to admins) rather than pretend it was sent.
            throw new IllegalStateException("Mail is not configured (MAIL_USERNAME/MAIL_PASSWORD unset)");
        }
        MimeMessage mime = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
        helper.setFrom(fromEmail, "Devansh Electricals");
        helper.setTo(recipient);
        helper.setSubject(message.subject());
        helper.setText(message.htmlBody(), true);
        mailSender.send(mime);
    }
}
