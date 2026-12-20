package com.devanshelectricals.notification.template;

/** {@code htmlBody} is used for email; {@code smsText} for SMS — every template provides both. */
public record RenderedMessage(String subject, String htmlBody, String smsText) {
}
