package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalResponses.*;
import com.devanshelectricals.rental.entity.*;
import com.devanshelectricals.rental.enums.InvoiceType;
import org.springframework.data.domain.Page;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Function;

/** Entity → response conversions. Callers pass in anything that needs a query (dues, deposit held...). */
public final class RentalMapper {

    private RentalMapper() {
    }

    public static <E, R> PagedResponse<R> paged(Page<E> page, Function<E, R> mapper) {
        return PagedResponse.<R>builder()
                .content(page.getContent().stream().map(mapper).toList())
                .pageNo(page.getNumber())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .last(page.isLast())
                .build();
    }

    public static PropertyResponse property(RentalProperty p, long unitCount, long occupiedCount) {
        return new PropertyResponse(p.getId(), p.getName(), p.getCategory().name(), p.getAddressLine1(), p.getAddressLine2(),
                p.getCity(), p.getState(), p.getPincode(), p.getNotes(), p.isActive(), unitCount, occupiedCount);
    }

    public static LeaseBrief leaseBrief(Lease l) {
        if (l == null) return null;
        return new LeaseBrief(l.getId(), l.getLeaseNumber(), l.getStatus().name(), l.getTenant().getId(), l.getTenant().getName(),
                l.getMonthlyRent(), l.getStartDate(), l.getEndDate());
    }

    public static UnitResponse unit(RentalUnit u, Lease current) {
        return new UnitResponse(u.getId(), u.getProperty().getId(), u.getProperty().getName(), u.getUnitNumber(),
                u.getUnitType().name(), u.getFloor(), u.getAreaSqFt(), u.getExpectedRent(), u.getStatus().name(),
                u.getNotes(), u.isActive(), leaseBrief(current));
    }

    public static TenantResponse tenant(Tenant t, int runningLeases, java.math.BigDecimal outstanding) {
        return new TenantResponse(t.getId(), t.getName(), t.getContactPerson(), t.getPhone(), t.getAlternatePhone(), t.getEmail(),
                t.getPan(), t.getGstin(), t.getAddress(), t.getNotes(), t.isActive(), runningLeases, outstanding, t.getCreatedAt());
    }

    public static TenantDocumentResponse document(TenantDocument d, LocalDate today) {
        boolean expired = d.getExpiryDate() != null && d.getExpiryDate().isBefore(today);
        return new TenantDocumentResponse(d.getId(), d.getTenant().getId(), d.getType().name(), d.getTitle(), d.getDocumentNumber(),
                d.getLink(), d.getExpiryDate(), expired, d.isVerified(), d.getNotes(), d.getCreatedAt());
    }

    public static LeaseResponse lease(Lease l, LeaseLedger.Figures f, LocalDate today) {
        RentalUnit u = l.getUnit();
        Tenant t = l.getTenant();
        Long daysToExpiry = l.isRunning() ? ChronoUnit.DAYS.between(today, l.getEndDate()) : null;
        return new LeaseResponse(l.getId(), l.getLeaseNumber(), l.getStatus().name(),
                u.getId(), u.getUnitNumber(), u.getUnitType().name(), u.getProperty().getId(), u.getProperty().getName(),
                t.getId(), t.getName(), t.getPhone(), t.getEmail(),
                l.getStartDate(), l.getEndDate(), l.getMonthlyRent(), l.getSecurityDeposit(),
                l.getRentDueDay(), l.getGraceDays(), l.getLateFeeType().name(), l.getLateFeeValue(),
                l.getEscalationPercent(), l.getEscalationAmount(), l.getEscalationIntervalMonths(), l.getNextEscalationDate(),
                l.isGstApplicable(), l.getGstRatePercent(), l.getLockInMonths(), l.getNoticePeriodDays(),
                l.getNoticeGivenOn(), l.getVacateOn(), l.getClosedOn(), l.getCloseReason(),
                l.getRenewedFromLeaseId(), l.getRenewedToLeaseId(), l.isRemindersEnabled(), l.getNotes(),
                f.outstanding(), f.overdue(), f.advance(), f.depositHeld(), daysToExpiry, l.getCreatedAt(), l.getRentDueTiming().name());
    }

    public static RentChangeResponse rentChange(RentChange c) {
        return new RentChangeResponse(c.getId(), c.getEffectiveFrom(), c.getOldRent(), c.getNewRent(), c.getReason(),
                c.isApplied(), c.getAppliedAt());
    }

    public static DepositTxnResponse deposit(DepositTransaction d) {
        return new DepositTxnResponse(d.getId(), d.getType().name(), d.getAmount(), d.getTxnDate(),
                d.getMode() != null ? d.getMode().name() : null, d.getReference(), d.getNote(), d.getPaymentId(), d.getCreatedAt());
    }

    public static AllocationLine allocation(PaymentAllocation a) {
        RentPayment p = a.getPayment();
        RentInvoice i = a.getInvoice();
        return new AllocationLine(p.getId(), p.getReceiptNumber(), i.getId(), i.getInvoiceNumber(), description(i),
                p.getReceivedOn(), p.getMode().name(), a.getAmount());
    }

    static String description(RentInvoice invoice) {
        return invoice.getType() == InvoiceType.RENT && invoice.getPeriodStart() != null && invoice.getPeriodEnd() != null
                ? BillingService.rentDescription(invoice.getPeriodStart(), invoice.getPeriodEnd()) : invoice.getDescription();
    }

    public static InvoiceResponse invoice(RentInvoice i, LocalDate today, List<AllocationLine> payments) {
        Lease l = i.getLease();
        long daysOverdue = i.isOpen() && today.isAfter(i.getDueDate()) ? ChronoUnit.DAYS.between(i.getDueDate(), today) : 0;
        return new InvoiceResponse(i.getId(), i.getInvoiceNumber(), i.getType().name(), i.getStatus().name(),
                l.getId(), l.getLeaseNumber(), l.getTenant().getId(), l.getTenant().getName(), l.getUnit().getId(),
                l.getUnit().getUnitNumber(), l.getUnit().getProperty().getName(), i.getPeriodMonth(), i.getPeriodStart(),
                i.getPeriodEnd(), description(i), i.getIssueDate(), i.getDueDate(), i.getBaseAmount(), i.getGstAmount(),
                i.getLateFee(), i.getWaivedAmount(), i.getTotalAmount(), i.getPaidAmount(), i.balance(), daysOverdue,
                i.getNotes(), payments);
    }

    public static PaymentResponse payment(RentPayment p, List<AllocationLine> allocations) {
        Lease l = p.getLease();
        return new PaymentResponse(p.getId(), p.getReceiptNumber(), l.getId(), l.getLeaseNumber(), l.getTenant().getId(),
                l.getTenant().getName(), l.getUnit().getUnitNumber(), l.getUnit().getProperty().getName(), p.getAmount(),
                p.getAllocatedAmount(), p.unallocated(), p.getMode().name(), p.getReceivedOn(), p.getReference(), p.getNote(),
                p.isVoided(), p.getVoidReason(), p.getRecordedBy(), p.getCreatedAt(), allocations);
    }
}
