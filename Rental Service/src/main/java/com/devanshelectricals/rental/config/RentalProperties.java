package com.devanshelectricals.rental.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "rental")
public record RentalProperties(
        String zone,
        Reminders reminders,
        Notifications notifications
) {
    public RentalProperties {
        if (zone == null || zone.isBlank()) zone = "Asia/Kolkata";
        if (reminders == null) reminders = new Reminders(3, 7, List.of(30, 7));
        if (notifications == null) notifications = new Notifications(true, true, false);
    }

    public record Reminders(int daysBeforeDue, int overdueRepeatDays, List<Integer> leaseExpiryDays) {
        public Reminders {
            if (daysBeforeDue < 0) daysBeforeDue = 3;
            if (overdueRepeatDays < 1) overdueRepeatDays = 7;
            if (leaseExpiryDays == null) leaseExpiryDays = List.of(30, 7);
        }
    }

    public record Notifications(boolean enabled, boolean invoiceIssued, boolean smsEnabled) {
    }
}
