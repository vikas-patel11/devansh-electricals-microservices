package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.rental.config.RentalProperties;
import com.devanshelectricals.rental.dto.ReportResponses.ReminderRunResult;
import com.devanshelectricals.rental.entity.Lease;
import com.devanshelectricals.rental.entity.ReminderLog;
import com.devanshelectricals.rental.entity.RentInvoice;
import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.enums.ReminderType;
import com.devanshelectricals.rental.event.RentalNotifier;
import com.devanshelectricals.rental.repository.LeaseRepository;
import com.devanshelectricals.rental.repository.ReminderLogRepository;
import com.devanshelectricals.rental.repository.RentInvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Map;

import static com.devanshelectricals.rental.service.BillingService.DAY_LABEL;
import static com.devanshelectricals.rental.service.PropertyService.RUNNING;

/**
 * Tenant reminders: rent due soon, rent overdue (repeated every N days) and
 * lease expiring. Each scheduled reminder is logged under a unique key, so
 * re-running the job on the same day never sends a duplicate.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderService {

    private final RentInvoiceRepository invoices;
    private final LeaseRepository leases;
    private final ReminderLogRepository reminderLog;
    private final RentalNotifier notifier;
    private final BillingService billing;
    private final RentalProperties properties;
    private final Clock clock;

    @Transactional
    public ReminderRunResult run(LocalDate today) {
        if (!properties.notifications().enabled()) {
            return new ReminderRunResult(0, 0, 0);
        }
        var cfg = properties.reminders();
        int dueSoon = 0, overdue = 0, expiring = 0;

        LocalDate dueOn = today.plusDays(cfg.daysBeforeDue());
        for (RentInvoice inv : invoices.findUnpaidDueOn(EnumSet.of(InvoiceStatus.DUE, InvoiceStatus.PARTIALLY_PAID), dueOn)) {
            if (send(inv.getLease(), ReminderType.DUE_SOON, "DUE_SOON:invoice:" + inv.getId(), inv.getId(),
                    "RENT_DUE_REMINDER", billing.invoiceParams(inv, inv.getLease()))) {
                dueSoon++;
            }
        }

        for (RentInvoice inv : invoices.findOverdue()) {
            Lease lease = inv.getLease();
            long daysLate = ChronoUnit.DAYS.between(inv.getDueDate().plusDays(lease.getGraceDays()), today);
            if (daysLate < 1 || (daysLate - 1) % cfg.overdueRepeatDays() != 0) {
                continue;
            }
            Map<String, String> params = billing.invoiceParams(inv, lease);
            params.put("daysOverdue", String.valueOf(ChronoUnit.DAYS.between(inv.getDueDate(), today)));
            if (send(lease, ReminderType.OVERDUE, "OVERDUE:invoice:" + inv.getId() + ":" + today, inv.getId(), "RENT_OVERDUE", params)) {
                overdue++;
            }
        }

        for (Lease lease : leases.findByStatusIn(RUNNING)) {
            long daysLeft = ChronoUnit.DAYS.between(today, lease.getEndDate());
            if (lease.getRenewedToLeaseId() != null || !cfg.leaseExpiryDays().contains((int) daysLeft)) {
                continue;
            }
            Map<String, String> params = Map.of(
                    "endDate", lease.getEndDate().format(DAY_LABEL),
                    "daysLeft", String.valueOf(daysLeft),
                    "unitLabel", BillingService.unitLabel(lease));
            if (send(lease, ReminderType.LEASE_EXPIRING, "EXPIRY:lease:" + lease.getId() + ":" + daysLeft, null, "RENT_LEASE_EXPIRING", params)) {
                expiring++;
            }
        }
        if (dueSoon + overdue + expiring > 0) {
            log.info("Rental reminders sent: dueSoon={}, overdue={}, leaseExpiring={}", dueSoon, overdue, expiring);
        }
        return new ReminderRunResult(dueSoon, overdue, expiring);
    }

    private boolean send(Lease lease, ReminderType type, String key, Long invoiceId, String template, Map<String, String> params) {
        if (!lease.isRemindersEnabled() || !notifier.canReach(lease.getTenant()) || reminderLog.existsByReminderKey(key)) {
            return false;
        }
        reminderLog.save(ReminderLog.builder().reminderKey(key).type(type).leaseId(lease.getId()).invoiceId(invoiceId).build());
        return notifier.notifyTenant(lease.getTenant(), template, params);
    }

    /** Owner pressed "Send reminder" on an invoice: always sends, no dedupe. */
    @Transactional(readOnly = true)
    public void remindNow(Long invoiceId) {
        RentInvoice inv = invoices.findById(invoiceId).orElseThrow(() -> new ResourceNotFoundException("Invoice", "id", invoiceId));
        if (!inv.isOpen()) {
            throw new BadRequestException("This invoice has nothing due");
        }
        Lease lease = inv.getLease();
        if (!notifier.canReach(lease.getTenant())) {
            throw new BadRequestException("Add an email address for " + lease.getTenant().getName() + " to send reminders");
        }
        LocalDate today = LocalDate.now(clock);
        Map<String, String> params = billing.invoiceParams(inv, lease);
        boolean late = today.isAfter(inv.getDueDate());
        if (late) {
            params.put("daysOverdue", String.valueOf(ChronoUnit.DAYS.between(inv.getDueDate(), today)));
        }
        notifier.notifyTenant(lease.getTenant(), late ? "RENT_OVERDUE" : "RENT_DUE_REMINDER", params);
    }
}
