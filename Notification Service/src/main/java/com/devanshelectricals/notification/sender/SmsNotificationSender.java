package com.devanshelectricals.notification.sender;

import com.devanshelectricals.notification.client.UserContact;
import com.devanshelectricals.notification.template.RenderedMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * SMS channel abstraction. No SMS gateway (MSG91, Twilio, AWS SNS, ...) is
 * configured in this environment, so this sender fails visibly unless
 * {@code notification.sms.log-only=true} is set for local development, in
 * which case it logs the message instead. A real provider plugs in by
 * replacing the body of {@link #send}; nothing else changes.
 */
@Slf4j
@Component
public class SmsNotificationSender implements NotificationSender {

    @Value("${notification.sms.log-only:false}")
    private boolean logOnly;

    @Override
    public String channel() {
        return "SMS";
    }

    @Override
    public String recipientFor(UserContact contact) {
        return contact.mobile();
    }

    @Override
    public void send(String recipient, RenderedMessage message) {
        if (logOnly) {
            log.info("[SMS log-only] to={} text=\"{}\"", recipient, message.smsText());
            return;
        }
        throw new IllegalStateException("No SMS provider configured");
    }
}
