package com.devanshelectricals.notification.sender;

import com.devanshelectricals.notification.client.UserContact;
import com.devanshelectricals.notification.template.RenderedMessage;

/** One implementation per channel. Throws on failure — the caller records it and schedules a retry. */
public interface NotificationSender {

    /** "EMAIL" or "SMS" — matches NotificationRequestedEvent.channel. */
    String channel();

    /** The address this channel delivers to (email address, mobile number), or null if the contact has none. */
    String recipientFor(UserContact contact);

    void send(String recipient, RenderedMessage message) throws Exception;
}
