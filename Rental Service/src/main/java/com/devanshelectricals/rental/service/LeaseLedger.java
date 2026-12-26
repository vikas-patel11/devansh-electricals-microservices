package com.devanshelectricals.rental.service;

import com.devanshelectricals.rental.entity.*;
import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Money questions about a lease: dues, advances and deposit held, plus the
 * renewal chain. A renewed lease and its predecessors form one account: a
 * payment on the new lease also settles dues left on the old one, and an
 * advance left on the old one is used by the new one's invoices.
 */
@Component
@RequiredArgsConstructor
public class LeaseLedger {

    private final LeaseRepository leases;
    private final RentInvoiceRepository invoices;
    private final RentPaymentRepository payments;
    private final DepositTransactionRepository deposits;

    /** This lease and every lease it was renewed from (newest first). */
    public List<Long> chainIds(Lease lease) {
        List<Long> ids = new ArrayList<>();
        ids.add(lease.getId());
        Long previous = lease.getRenewedFromLeaseId();
        while (previous != null && !ids.contains(previous) && ids.size() < 50) {
            ids.add(previous);
            previous = leases.findById(previous).map(Lease::getRenewedFromLeaseId).orElse(null);
        }
        return ids;
    }

    public Figures figures(Lease lease) {
        BigDecimal outstanding = BigDecimal.ZERO;
        BigDecimal overdue = BigDecimal.ZERO;
        for (RentInvoice i : invoices.findOpenByLeases(List.of(lease.getId()))) {
            outstanding = outstanding.add(i.balance());
            if (i.getStatus() == InvoiceStatus.OVERDUE) overdue = overdue.add(i.balance());
        }
        BigDecimal advance = payments.findWithUnallocated(List.of(lease.getId())).stream()
                .map(RentPayment::unallocated).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Figures(Money.nz(outstanding), Money.nz(overdue), Money.nz(advance), depositHeld(lease.getId()));
    }

    public BigDecimal depositHeld(Long leaseId) {
        return Money.nz(deposits.findByLeaseIdOrderByTxnDateAscIdAsc(leaseId).stream()
                .map(DepositTransaction::signedAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    public BigDecimal tenantOutstanding(Long tenantId) {
        return Money.nz(invoices.findOpenByTenant(tenantId).stream()
                .map(RentInvoice::balance).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    public record Figures(BigDecimal outstanding, BigDecimal overdue, BigDecimal advance, BigDecimal depositHeld) {
    }
}
