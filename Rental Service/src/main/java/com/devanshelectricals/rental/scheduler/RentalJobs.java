package com.devanshelectricals.rental.scheduler;

import com.devanshelectricals.rental.service.BillingService;
import com.devanshelectricals.rental.service.LeaseService;
import com.devanshelectricals.rental.service.ReminderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Daily rental jobs. Every step is idempotent (unique invoice per lease-month,
 * late fee once per invoice, reminder log keys), so a missed or repeated run
 * just catches up. Designed for one Rental Service instance; running several
 * would still not double-bill, but could race on the same rows.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RentalJobs {

    private final LeaseService leaseService;
    private final BillingService billingService;
    private final ReminderService reminderService;
    private final Clock clock;

    @Scheduled(cron = "${rental.jobs.billing-cron:0 30 0 * * *}", zone = "${rental.zone:Asia/Kolkata}")
    public void billing() {
        LocalDate today = LocalDate.now(clock);
        boolean failed = false;
        try {
            int changes = leaseService.applyDueRentChanges(today);
            if (changes > 0) log.info("Applied {} rent change(s)", changes);
        } catch (Exception ex) {
            failed = true;
            log.error("Rent change step failed", ex);
        }
        try {
            if (billingService.generateForCurrentCycles().failed() > 0) failed = true;
        } catch (Exception ex) {
            failed = true;
            log.error("Rent invoice step failed", ex);
        }
        try {
            int overdue = billingService.markOverdue(today);
            if (overdue > 0) log.info("{} rent invoice(s) became overdue", overdue);
        } catch (Exception ex) {
            failed = true;
            log.error("Overdue step failed", ex);
        }
        if (failed) throw new IllegalStateException("Billing run incomplete; see rental service logs.");
    }

    @Scheduled(cron = "${rental.jobs.reminder-cron:0 0 9 * * *}", zone = "${rental.zone:Asia/Kolkata}")
    public void reminders() {
        try {
            reminderService.run(LocalDate.now(clock));
        } catch (Exception ex) {
            log.error("Rental reminder job failed", ex);
        }
    }
}
