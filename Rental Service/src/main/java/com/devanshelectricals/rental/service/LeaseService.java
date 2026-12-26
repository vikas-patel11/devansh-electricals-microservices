package com.devanshelectricals.rental.service;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalRequests.*;
import com.devanshelectricals.rental.dto.RentalResponses.*;
import com.devanshelectricals.rental.entity.*;
import com.devanshelectricals.rental.enums.*;
import com.devanshelectricals.rental.event.RentalNotifier;
import com.devanshelectricals.rental.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.Set;

import static com.devanshelectricals.rental.service.BillingService.DAY_LABEL;
import static com.devanshelectricals.rental.service.PropertyService.RUNNING;
import static com.devanshelectricals.rental.service.PropertyService.blankToNull;
import static com.devanshelectricals.rental.service.PropertyService.likePattern;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeaseService {

    private final LeaseRepository leases;
    private final RentalUnitRepository units;
    private final TenantRepository tenants;
    private final RentChangeRepository rentChanges;
    private final DepositTransactionRepository deposits;
    private final BillingService billing;
    private final LeaseLedger ledger;
    private final RentalNotifier notifier;
    private final Clock clock;

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    // ───────────────────────────────────────────── queries

    @Transactional(readOnly = true)
    public PagedResponse<LeaseResponse> search(LeaseStatus status, Long propertyId, Long unitId, Long tenantId, String search,
                                               int page, int size) {
        LocalDate today = today();
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Order.asc("status"), Sort.Order.asc("endDate")));
        return RentalMapper.paged(leases.search(status, propertyId, unitId, tenantId, likePattern(search), pageable),
                l -> RentalMapper.lease(l, ledger.figures(l), today));
    }

    @Transactional(readOnly = true)
    public LeaseResponse get(Long id) {
        return response(lease(id));
    }

    private LeaseResponse response(Lease l) {
        return RentalMapper.lease(l, ledger.figures(l), today());
    }

    // ───────────────────────────────────────────── create / edit

    @Transactional
    public LeaseResponse create(LeaseRequest req, String actor) {
        RentalUnit unit = units.findById(req.unitId()).orElseThrow(() -> new ResourceNotFoundException("Unit", "id", req.unitId()));
        Tenant tenant = tenants.findById(req.tenantId()).orElseThrow(() -> new ResourceNotFoundException("Tenant", "id", req.tenantId()));
        if (!unit.isActive()) throw new BadRequestException("Unit " + unit.getUnitNumber() + " is inactive");
        if (unit.getStatus() == UnitStatus.OWNER_OCCUPIED) throw new BadRequestException("Unit " + unit.getUnitNumber() + " is marked for owner use");
        if (!tenant.isActive()) throw new BadRequestException("Tenant " + tenant.getName() + " is inactive");
        boolean activate = Boolean.TRUE.equals(req.activate());
        if (!activate && (Money.positive(req.depositReceived()) || Money.positive(req.openingBalance())
                || req.paidThrough() != null || req.historicalPayments() != null)) {
            throw new BadRequestException("Deposit received and opening balance are recorded when the lease is activated");
        }
        LocalDate today = today();
        YearMonth paidThrough = null;
        if (req.paidThrough() != null && !req.paidThrough().isBlank()) {
            try {
                paidThrough = YearMonth.parse(req.paidThrough());
            } catch (java.time.format.DateTimeParseException ex) {
                throw new BadRequestException("Paid through must be a valid month in yyyy-MM format");
            }
            if (paidThrough.isBefore(YearMonth.from(req.startDate())) || paidThrough.isAfter(YearMonth.from(today))) {
                throw new BadRequestException("Paid through must be between the lease start and the current month");
            }
            if (BillingService.cycleStart(req.startDate(), paidThrough).isAfter(today)) {
                throw new BadRequestException("The selected rent cycle has not started yet");
            }
            if (req.paidOn() == null || req.paidOn().isAfter(today) || req.paidMode() == null || req.paidMode() == PaymentMode.DEPOSIT_ADJUSTMENT) {
                throw new BadRequestException("Enter a valid payment date and mode for paid rent");
            }
        } else if (req.paidOn() != null || req.paidMode() != null) {
            throw new BadRequestException("Enter the paid-through month with the payment date and mode");
        }
        if (req.historicalPayments() != null) {
            if (paidThrough != null) throw new BadRequestException("Use either paid through or individual historical payments, not both");
            for (HistoricalRentPaymentRequest payment : req.historicalPayments()) {
                if (payment == null || payment.month() == null || !payment.month().matches("\\d{4}-(0[1-9]|1[0-2])")
                        || !Money.positive(payment.amount()) || payment.receivedOn() == null
                        || payment.receivedOn().isAfter(today) || payment.mode() == null || payment.mode() == PaymentMode.DEPOSIT_ADJUSTMENT) {
                    throw new BadRequestException("Each historical payment needs a valid month, amount, date and mode");
                }
                YearMonth month = YearMonth.parse(payment.month());
                if (month.isBefore(YearMonth.from(req.startDate())) || month.isAfter(YearMonth.from(today))) {
                    throw new BadRequestException("Payment month must be between the lease start and the current month");
                }
                if (BillingService.cycleStart(req.startDate(), month).isAfter(today)) {
                    throw new BadRequestException("The selected rent cycle has not started yet");
                }
            }
        }

        Lease lease = Lease.builder().unit(unit).tenant(tenant).build();
        applyTerms(lease, req);
        validateTerms(lease);
        lease = leases.save(lease);
        lease.setLeaseNumber(String.format("LSE-%06d", lease.getId()));
        syncSchedule(lease, req.rentSchedule(), true);

        if (activate) {
            activate(lease, today, false);
            if (paidThrough != null) {
                List<RentInvoice> historical = new ArrayList<>();
                for (YearMonth month = YearMonth.from(lease.getStartDate()); !month.isAfter(paidThrough); month = month.plusMonths(1)) {
                    RentInvoice invoice = billing.generate(lease, month, today, true, null, true);
                    if (invoice != null) historical.add(invoice);
                }
                billing.recordHistoricalPayment(lease, historical, req.paidMode(), req.paidOn(), actor);
            }
            if (req.historicalPayments() != null) {
                YearMonth current = YearMonth.from(today);
                boolean currentHasPayment = req.historicalPayments().stream().anyMatch(p -> p.month().equals(current.toString()));
                Map<YearMonth, RentInvoice> historical = new HashMap<>();
                for (YearMonth month = YearMonth.from(lease.getStartDate()); month.isBefore(current) || (currentHasPayment && month.equals(current)); month = month.plusMonths(1)) {
                    RentInvoice invoice = billing.generate(lease, month, today, true, null, true);
                    if (invoice != null) historical.put(month, invoice);
                }
                for (HistoricalRentPaymentRequest payment : req.historicalPayments()) {
                    RentInvoice invoice = historical.get(YearMonth.parse(payment.month()));
                    if (invoice == null) throw new BadRequestException("No rent invoice exists for " + payment.month());
                    billing.recordHistoricalPayment(lease, invoice, payment.amount(), payment.mode(), payment.receivedOn(), actor);
                }
            }
            billing.generateCurrentCycle(lease, today);
            if (Money.positive(req.depositReceived())) {
                deposits.save(DepositTransaction.builder().lease(lease).type(DepositTxnType.RECEIVED)
                        .amount(Money.nz(req.depositReceived()))
                        .txnDate(req.depositReceivedOn() != null ? req.depositReceivedOn() : lease.getStartDate())
                        .mode(req.depositMode() != null ? req.depositMode() : PaymentMode.CASH)
                        .note("Recorded when the lease was created").build());
            }
            if (Money.positive(req.openingBalance())) {
                billing.createCharge(lease, "Opening balance (dues before " + today.format(DAY_LABEL) + ")",
                        req.openingBalance(), false, today, "Carried over when the lease was added by " + actor, today);
            }
        }
        return response(lease);
    }

    @Transactional
    public LeaseResponse update(Long id, LeaseRequest req) {
        Lease lease = lease(id);
        LocalDate today = today();
        switch (lease.getStatus()) {
            case DRAFT -> {
                if (!lease.getUnit().getId().equals(req.unitId())) {
                    lease.setUnit(units.findById(req.unitId()).orElseThrow(() -> new ResourceNotFoundException("Unit", "id", req.unitId())));
                }
                if (lease.getUnit().getStatus() == UnitStatus.OWNER_OCCUPIED) {
                    throw new BadRequestException("This unit is marked for owner use");
                }
                if (!lease.getTenant().getId().equals(req.tenantId())) {
                    lease.setTenant(tenants.findById(req.tenantId()).orElseThrow(() -> new ResourceNotFoundException("Tenant", "id", req.tenantId())));
                }
                applyTerms(lease, req);
            }
            case ACTIVE, NOTICE -> {
                if (!lease.getUnit().getId().equals(req.unitId()) || !lease.getTenant().getId().equals(req.tenantId())
                        || !lease.getStartDate().equals(req.startDate())) {
                    throw new BadRequestException("Unit, tenant and start date can't change after activation. Close this lease and create a new one.");
                }
                if (lease.getMonthlyRent().compareTo(req.monthlyRent()) != 0) {
                    throw new BadRequestException("Use 'Change rent' to revise the rent, so the change is recorded with its effective date");
                }
                BigDecimal oldEscalation = lease.getEscalationPercent();
                BigDecimal oldEscalationAmount = lease.getEscalationAmount();
                int oldInterval = lease.getEscalationIntervalMonths();
                applyTerms(lease, req);
                if (oldEscalation.compareTo(lease.getEscalationPercent()) != 0 || oldEscalationAmount.compareTo(lease.getEscalationAmount()) != 0 || oldInterval != lease.getEscalationIntervalMonths()
                        || lease.getNextEscalationDate() == null || lease.getNextEscalationDate().isAfter(lease.getEndDate())) {
                    lease.setNextEscalationDate(nextEscalation(lease, today));
                }
            }
            default -> throw new BadRequestException("A closed lease can't be edited");
        }
        validateTerms(lease);
        syncSchedule(lease, req.rentSchedule(), false);
        return response(lease);
    }

    private void applyTerms(Lease lease, LeaseRequest req) {
        lease.setStartDate(req.startDate());
        lease.setEndDate(req.endDate());
        lease.setMonthlyRent(Money.nz(req.monthlyRent()));
        lease.setSecurityDeposit(Money.nz(req.securityDeposit()));
        lease.setRentDueDay(req.rentDueDay() != null ? req.rentDueDay()
                : lease.getId() == null ? req.startDate().getDayOfMonth() : lease.getRentDueDay());
        if (req.rentDueTiming() != null) lease.setRentDueTiming(req.rentDueTiming());
        lease.setGraceDays(req.graceDays() != null ? req.graceDays() : 0);
        lease.setLateFeeType(req.lateFeeType() != null ? req.lateFeeType() : LateFeeType.NONE);
        lease.setLateFeeValue(Money.nz(req.lateFeeValue()));
        lease.setEscalationPercent(Money.nz(req.escalationPercent()));
        lease.setEscalationAmount(Money.nz(req.escalationAmount()));
        lease.setEscalationIntervalMonths(req.escalationIntervalMonths() != null ? req.escalationIntervalMonths() : 12);
        lease.setGstApplicable(Boolean.TRUE.equals(req.gstApplicable()));
        lease.setGstRatePercent(req.gstRatePercent() != null ? Money.nz(req.gstRatePercent()) : new BigDecimal("18.00"));
        lease.setLockInMonths(req.lockInMonths() != null ? req.lockInMonths() : 0);
        lease.setNoticePeriodDays(req.noticePeriodDays() != null ? req.noticePeriodDays() : 30);
        lease.setRemindersEnabled(req.remindersEnabled() == null || req.remindersEnabled());
        lease.setNotes(blankToNull(req.notes()));
    }

    private void validateTerms(Lease lease) {
        if (!lease.getEndDate().isAfter(lease.getStartDate())) {
            throw new BadRequestException("End date must be after the start date");
        }
        if (lease.getLateFeeType() == LateFeeType.PERCENT && lease.getLateFeeValue().compareTo(new BigDecimal("100")) > 0) {
            throw new BadRequestException("Late fee percentage can't exceed 100%");
        }
        if (lease.getLateFeeType() != LateFeeType.NONE && lease.getLateFeeValue().signum() <= 0) {
            throw new BadRequestException("Enter the late fee amount or percentage");
        }
    }

    @Transactional
    public void deleteDraft(Long id) {
        Lease lease = lease(id);
        if (lease.getStatus() != LeaseStatus.DRAFT) {
            throw new BadRequestException("Only a draft lease can be deleted. Close a running lease instead.");
        }
        leases.delete(lease);
    }

    // ───────────────────────────────────────────── lifecycle

    @Transactional
    public LeaseResponse activate(Long id) {
        Lease lease = lease(id);
        activate(lease, today());
        return response(lease);
    }

    private void activate(Lease lease, LocalDate today) {
        activate(lease, today, true);
    }

    private void activate(Lease lease, LocalDate today, boolean generateCurrent) {
        if (lease.getStatus() != LeaseStatus.DRAFT) {
            throw new BadRequestException("Only a draft lease can be activated");
        }
        if (!lease.getEndDate().isAfter(today)) {
            throw new BadRequestException("This lease has already ended. Enter the current agreement's dates.");
        }
        RentalUnit unit = lease.getUnit();
        if (unit.getStatus() == UnitStatus.OWNER_OCCUPIED) {
            throw new BadRequestException("This unit is marked for owner use");
        }
        if (leases.existsByUnitIdAndStatusIn(unit.getId(), RUNNING)) {
            throw new ConflictException("Unit " + unit.getUnitNumber() + " already has a running lease");
        }
        lease.setStatus(LeaseStatus.ACTIVE);
        for (RentChange change : chronologicalChanges(lease.getId())) {
            if (!change.isApplied() && !change.getEffectiveFrom().isAfter(today)) applyChange(change);
        }
        lease.setNextEscalationDate(nextEscalation(lease, today));
        unit.setStatus(UnitStatus.OCCUPIED);
        if (generateCurrent) billing.generateCurrentCycle(lease, today);
        log.info("Lease {} activated for unit {}", lease.getLeaseNumber(), unit.getUnitNumber());
    }

    @Transactional
    public LeaseResponse giveNotice(Long id, NoticeRequest req) {
        Lease lease = lease(id);
        if (lease.getStatus() != LeaseStatus.ACTIVE) {
            throw new BadRequestException("Notice can only be recorded on an active lease");
        }
        if (req.vacateOn().isBefore(req.noticeGivenOn())) {
            throw new BadRequestException("Move-out date can't be before the notice date");
        }
        if (req.vacateOn().isAfter(lease.getEndDate())) {
            throw new BadRequestException("Move-out date is after the lease end date. Renew the lease instead.");
        }
        lease.setStatus(LeaseStatus.NOTICE);
        lease.setNoticeGivenOn(req.noticeGivenOn());
        lease.setVacateOn(req.vacateOn());
        if (blankToNull(req.note()) != null) {
            lease.setNotes(BillingService.appendNote(lease.getNotes(), "Notice: " + req.note().trim()));
        }
        lease.getUnit().setStatus(UnitStatus.NOTICE_PERIOD);
        billing.cancelRentAfter(lease, req.vacateOn(), "Tenant moving out on " + req.vacateOn().format(DAY_LABEL), false);
        return response(lease);
    }

    @Transactional
    public LeaseResponse withdrawNotice(Long id) {
        Lease lease = lease(id);
        if (lease.getStatus() != LeaseStatus.NOTICE) {
            throw new BadRequestException("This lease isn't under notice");
        }
        lease.setStatus(LeaseStatus.ACTIVE);
        lease.setNoticeGivenOn(null);
        lease.setVacateOn(null);
        lease.getUnit().setStatus(UnitStatus.OCCUPIED);
        // Rent for any month skipped while under notice is raised by the next billing run, or now for this month.
        billing.generateCurrentCycle(lease, today());
        return response(lease);
    }

    /** Tenant has moved out: EXPIRED if at/after the end date, otherwise TERMINATED. Dues stay collectable. */
    @Transactional
    public LeaseResponse close(Long id, CloseLeaseRequest req) {
        Lease lease = lease(id);
        if (!lease.isRunning()) {
            throw new BadRequestException("Only an active lease can be closed");
        }
        if (req.closedOn().isBefore(lease.getStartDate())) {
            throw new BadRequestException("Move-out date can't be before the lease start");
        }
        lease.setStatus(req.closedOn().isBefore(lease.getEndDate()) ? LeaseStatus.TERMINATED : LeaseStatus.EXPIRED);
        lease.setClosedOn(req.closedOn());
        lease.setVacateOn(req.closedOn());
        lease.setCloseReason(blankToNull(req.reason()));
        lease.setNextEscalationDate(null);
        RentalUnit unit = lease.getUnit();
        if (unit.getStatus() != UnitStatus.MAINTENANCE) {
            unit.setStatus(UnitStatus.VACANT);
        }
        billing.cancelRentAfter(lease, req.closedOn(), "Lease closed, tenant left on " + req.closedOn().format(DAY_LABEL), true);
        return response(lease);
    }

    /** Replaces the lease with a new one for the same tenant and unit; dues, advances and (optionally) deposit carry over. */
    @Transactional
    public LeaseResponse renew(Long id, RenewLeaseRequest req) {
        Lease old = lease(id);
        if (!old.isRunning()) {
            throw new BadRequestException("Only an active lease can be renewed");
        }
        LocalDate today = today();
        LocalDate newStart = req.startDate() != null ? req.startDate() : old.getEndDate().plusDays(1);
        if (!newStart.isAfter(old.getStartDate())) {
            throw new BadRequestException("The renewal must start after the current lease started");
        }
        if (!req.endDate().isAfter(newStart)) {
            throw new BadRequestException("New end date must be after the new start date");
        }

        // Close the old lease on the day before the renewal starts.
        LocalDate oldLastDay = newStart.minusDays(1);
        if (oldLastDay.isBefore(old.getEndDate())) {
            old.setEndDate(oldLastDay);
        }
        old.setStatus(LeaseStatus.RENEWED);
        old.setClosedOn(old.getEndDate());
        old.setCloseReason("Renewed");
        old.setVacateOn(null);
        old.setNextEscalationDate(null);
        billing.cancelRentAfter(old, old.getEndDate(), "Replaced by renewal", true);

        Lease renewed = Lease.builder()
                .unit(old.getUnit())
                .tenant(old.getTenant())
                .status(LeaseStatus.ACTIVE)
                .startDate(newStart)
                .endDate(req.endDate())
                .monthlyRent(Money.nz(req.monthlyRent()))
                .securityDeposit(req.securityDeposit() != null ? Money.nz(req.securityDeposit()) : old.getSecurityDeposit())
                .rentDueDay(old.getRentDueDay())
                .rentDueTiming(old.getRentDueTiming())
                .graceDays(old.getGraceDays())
                .lateFeeType(old.getLateFeeType())
                .lateFeeValue(old.getLateFeeValue())
                .escalationPercent(req.escalationPercent() != null ? Money.nz(req.escalationPercent()) : old.getEscalationPercent())
                .escalationAmount(req.escalationAmount() != null ? Money.nz(req.escalationAmount()) : old.getEscalationAmount())
                .escalationIntervalMonths(req.escalationIntervalMonths() != null ? req.escalationIntervalMonths() : old.getEscalationIntervalMonths())
                .gstApplicable(old.isGstApplicable())
                .gstRatePercent(old.getGstRatePercent())
                .lockInMonths(old.getLockInMonths())
                .noticePeriodDays(old.getNoticePeriodDays())
                .remindersEnabled(old.isRemindersEnabled())
                .renewedFromLeaseId(old.getId())
                .notes(blankToNull(req.notes()))
                .build();
        renewed = leases.save(renewed);
        renewed.setLeaseNumber(String.format("LSE-%06d", renewed.getId()));
        renewed.setNextEscalationDate(nextEscalation(renewed, today));
        old.setRenewedToLeaseId(renewed.getId());
        old.getUnit().setStatus(UnitStatus.OCCUPIED);

        if (req.transferDeposit() == null || req.transferDeposit()) {
            BigDecimal held = ledger.depositHeld(old.getId());
            if (held.signum() > 0) {
                deposits.save(DepositTransaction.builder().lease(old).type(DepositTxnType.TRANSFER_OUT).amount(held)
                        .txnDate(newStart).note("Moved to " + renewed.getLeaseNumber()).build());
                deposits.save(DepositTransaction.builder().lease(renewed).type(DepositTxnType.TRANSFER_IN).amount(held)
                        .txnDate(newStart).note("Moved from " + old.getLeaseNumber()).build());
            }
        }
        if (Money.nz(old.getMonthlyRent()).compareTo(renewed.getMonthlyRent()) != 0) {
            rentChanges.save(RentChange.builder().lease(renewed).effectiveFrom(newStart).oldRent(old.getMonthlyRent())
                    .newRent(renewed.getMonthlyRent()).reason("Renewal").applied(true).appliedAt(LocalDateTime.now(clock)).build());
        }
        billing.generateCurrentCycle(renewed, today);
        log.info("Lease {} renewed as {}", old.getLeaseNumber(), renewed.getLeaseNumber());
        return response(renewed);
    }

    // ───────────────────────────────────────────── rent changes & escalation

    @Transactional(readOnly = true)
    public List<RentChangeResponse> rentChanges(Long leaseId) {
        lease(leaseId);
        return rentChanges.findByLeaseIdOrderByEffectiveFromDescIdDesc(leaseId).stream().map(RentalMapper::rentChange).toList();
    }

    @Transactional
    public RentChangeResponse scheduleRentChange(Long leaseId, RentChangeRequest req) {
        Lease lease = lease(leaseId);
        if (!lease.isRunning()) {
            throw new BadRequestException("Rent can only be changed on an active lease");
        }
        validateFutureChange(lease, req.effectiveFrom(), null);
        RentChange change = rentChanges.save(RentChange.builder().lease(lease).effectiveFrom(req.effectiveFrom())
                .oldRent(lease.getMonthlyRent()).newRent(Money.nz(req.newRent()))
                .reason(blankToNull(req.reason()) != null ? req.reason().trim() : "Rent revised").build());
        refreshFutureOldRents(lease);
        return RentalMapper.rentChange(change);
    }

    @Transactional
    public RentChangeResponse updateRentChange(Long leaseId, Long changeId, RentChangeRequest req) {
        Lease lease = lease(leaseId);
        RentChange change = editableChange(lease, changeId);
        validateFutureChange(lease, req.effectiveFrom(), changeId);
        change.setEffectiveFrom(req.effectiveFrom());
        change.setNewRent(Money.nz(req.newRent()));
        change.setReason(blankToNull(req.reason()));
        rentChanges.flush();
        refreshFutureOldRents(lease);
        return RentalMapper.rentChange(change);
    }

    @Transactional
    public void deleteRentChange(Long leaseId, Long changeId) {
        Lease lease = lease(leaseId);
        rentChanges.delete(editableChange(lease, changeId));
        rentChanges.flush();
        refreshFutureOldRents(lease);
    }

    private RentChange editableChange(Lease lease, Long id) {
        RentChange change = rentChanges.findById(id).orElseThrow(() -> new ResourceNotFoundException("Rent change", "id", id));
        if (!change.getLease().getId().equals(lease.getId())) throw new ResourceNotFoundException("Rent change", "id", id);
        if ((!lease.isRunning() && lease.getStatus() != LeaseStatus.DRAFT) || change.isApplied() || !change.getEffectiveFrom().isAfter(today())) {
            throw new BadRequestException("Only future rent changes on an editable lease can be changed");
        }
        return change;
    }

    private void validateFutureChange(Lease lease, LocalDate date, Long exceptId) {
        if (!date.isAfter(today()) || date.isBefore(lease.getStartDate()) || date.isAfter(lease.getEndDate())) {
            throw new BadRequestException("Effective date must be in the future and within the lease");
        }
        if (chronologicalChanges(lease.getId()).stream().anyMatch(c -> c.getEffectiveFrom().equals(date) && !c.getId().equals(exceptId))) {
            throw new BadRequestException("A rent change already exists on this date");
        }
    }

    private List<RentChange> chronologicalChanges(Long leaseId) {
        List<RentChange> result = new ArrayList<>(rentChanges.findByLeaseIdOrderByEffectiveFromDescIdDesc(leaseId));
        result.sort(Comparator.comparing(RentChange::getEffectiveFrom).thenComparing(RentChange::getId));
        return result;
    }

    private void refreshFutureOldRents(Lease lease) {
        BigDecimal previous = lease.getMonthlyRent();
        for (RentChange change : chronologicalChanges(lease.getId())) {
            if (!change.isApplied()) {
                change.setOldRent(previous);
                previous = change.getNewRent();
            }
        }
    }

    private void syncSchedule(Lease lease, List<RentStepRequest> steps, boolean creating) {
        if (steps == null) return;
        List<RentChange> existing = chronologicalChanges(lease.getId());
        Set<Long> retained = new HashSet<>();
        Set<LocalDate> dates = new HashSet<>();
        for (RentStepRequest step : steps) {
            if (step.effectiveFrom().isBefore(lease.getStartDate()) || step.effectiveFrom().isAfter(lease.getEndDate())
                    || !dates.add(step.effectiveFrom())) {
                throw new BadRequestException("Each rent step needs a unique date within the lease");
            }
            if (step.id() == null) {
                if (!creating && !step.effectiveFrom().isAfter(today())) throw new BadRequestException("New rent steps must be in the future");
            } else {
                RentChange old = existing.stream().filter(c -> c.getId().equals(step.id())).findFirst()
                        .orElseThrow(() -> new BadRequestException("Rent step not found on this lease"));
                if (!retained.add(step.id())) throw new BadRequestException("Duplicate rent step");
                if (old.isApplied() || !old.getEffectiveFrom().isAfter(today())) {
                    if (!old.getEffectiveFrom().equals(step.effectiveFrom()) || old.getNewRent().compareTo(step.newRent()) != 0
                            || !java.util.Objects.equals(blankToNull(old.getReason()), blankToNull(step.reason()))) {
                        throw new BadRequestException("Past rent steps are read-only");
                    }
                } else if (!step.effectiveFrom().isAfter(today())) {
                    throw new BadRequestException("Rent steps must remain in the future");
                }
            }
        }
        for (RentChange old : existing) {
            if (!retained.contains(old.getId())) {
                if (old.isApplied() || !old.getEffectiveFrom().isAfter(today())) throw new BadRequestException("Past rent steps cannot be removed");
                rentChanges.delete(old);
            }
        }
        rentChanges.flush();
        for (RentStepRequest step : steps) {
            RentChange change = step.id() == null ? RentChange.builder().lease(lease).build()
                    : existing.stream().filter(c -> c.getId().equals(step.id())).findFirst().orElseThrow();
            change.setEffectiveFrom(step.effectiveFrom());
            change.setNewRent(Money.nz(step.newRent()));
            change.setReason(blankToNull(step.reason()));
            rentChanges.save(change);
        }
        rentChanges.flush();
        if (creating) {
            BigDecimal previous = lease.getMonthlyRent();
            for (RentChange change : chronologicalChanges(lease.getId())) {
                change.setOldRent(previous);
                previous = change.getNewRent();
            }
        } else {
            refreshFutureOldRents(lease);
        }
    }

    /**
     * Daily: applies rent changes whose date has come, then automatic escalations.
     * Invoices raised afterwards (e.g. next month's) use the new rent.
     */
    @Transactional
    public int applyDueRentChanges(LocalDate today) {
        int applied = 0;
        for (RentChange change : rentChanges.findPendingDue(today)) {
            if (change.getLease().isRunning()) {
                applyChange(change);
                applied++;
            } else {
                change.setApplied(true);
                change.setAppliedAt(LocalDateTime.now(clock));
                change.setReason(BillingService.appendNote(change.getReason(), "Skipped: lease no longer active"));
            }
        }
        for (Lease lease : leases.findDueForEscalation(RUNNING, today)) {
            while (lease.getNextEscalationDate() != null && !lease.getNextEscalationDate().isAfter(today)) {
                LocalDate on = lease.getNextEscalationDate();
                boolean fixedIncrease = lease.getEscalationAmount().signum() > 0;
                BigDecimal increase = fixedIncrease ? lease.getEscalationAmount()
                        : Money.percentOf(lease.getMonthlyRent(), lease.getEscalationPercent());
                BigDecimal newRent = Money.rupees(lease.getMonthlyRent().add(increase));
                rentChanges.save(RentChange.builder().lease(lease).effectiveFrom(on).oldRent(lease.getMonthlyRent()).newRent(newRent)
                        .reason("Automatic escalation " + (fixedIncrease ? "₹" + lease.getEscalationAmount().stripTrailingZeros().toPlainString()
                                : lease.getEscalationPercent().stripTrailingZeros().toPlainString() + "%"))
                        .applied(true).appliedAt(LocalDateTime.now(clock)).build());
                lease.setMonthlyRent(newRent);
                LocalDate next = on.plusMonths(lease.getEscalationIntervalMonths());
                lease.setNextEscalationDate(next.isAfter(lease.getEndDate()) ? null : next);
                applied++;
                log.info("Lease {} rent escalated to {} from {}", lease.getLeaseNumber(), newRent, on);
            }
        }
        return applied;
    }

    private void applyChange(RentChange change) {
        Lease lease = change.getLease();
        change.setOldRent(lease.getMonthlyRent());
        lease.setMonthlyRent(change.getNewRent());
        change.setApplied(true);
        change.setAppliedAt(LocalDateTime.now(clock));
    }

    /** First escalation date after today within the lease, or null if there's no escalation. */
    private LocalDate nextEscalation(Lease lease, LocalDate today) {
        if ((lease.getEscalationPercent().signum() <= 0 && lease.getEscalationAmount().signum() <= 0) || lease.getEscalationIntervalMonths() < 1) {
            return null;
        }
        LocalDate next = lease.getStartDate().plusMonths(lease.getEscalationIntervalMonths());
        while (!next.isAfter(today)) {
            next = next.plusMonths(lease.getEscalationIntervalMonths());
        }
        return next.isAfter(lease.getEndDate()) ? null : next;
    }

    // ───────────────────────────────────────────── deposit

    @Transactional(readOnly = true)
    public DepositSummary deposit(Long leaseId) {
        return depositSummary(lease(leaseId));
    }

    @Transactional
    public DepositSummary addDepositTransaction(Long leaseId, DepositTxnRequest req, String actor) {
        Lease lease = lease(leaseId);
        if (lease.getStatus() == LeaseStatus.DRAFT) {
            throw new BadRequestException("Activate the lease before recording deposit");
        }
        if (req.type() == DepositTxnType.TRANSFER_IN || req.type() == DepositTxnType.TRANSFER_OUT) {
            throw new BadRequestException("Deposit transfers happen automatically on renewal");
        }
        BigDecimal amount = Money.nz(req.amount());
        LocalDate on = req.txnDate() != null ? req.txnDate() : today();
        if (on.isAfter(today())) {
            throw new BadRequestException("Date can't be in the future");
        }
        BigDecimal held = ledger.depositHeld(leaseId);
        if (req.type() != DepositTxnType.RECEIVED && amount.compareTo(held) > 0) {
            throw new BadRequestException("Only ₹" + held.toPlainString() + " of deposit is held");
        }
        DepositTransaction txn = DepositTransaction.builder().lease(lease).type(req.type()).amount(amount).txnDate(on)
                .mode(req.mode()).reference(blankToNull(req.reference())).note(blankToNull(req.note())).build();
        if (req.type() == DepositTxnType.ADJUSTED_TO_RENT) {
            RentPayment payment = billing.payFromDeposit(lease, amount, on, "From security deposit", actor);
            txn.setPaymentId(payment.getId());
            txn.setMode(PaymentMode.DEPOSIT_ADJUSTMENT);
            txn.setReference(payment.getReceiptNumber());
        }
        deposits.save(txn);
        if (req.type() == DepositTxnType.REFUNDED && lease.isRemindersEnabled()) {
            notifier.notifyTenant(lease.getTenant(), "RENT_DEPOSIT_REFUNDED", Map.of(
                    "amount", amount.toPlainString(),
                    "refundedOn", on.format(DAY_LABEL),
                    "unitLabel", BillingService.unitLabel(lease)));
        }
        return depositSummary(lease);
    }

    private DepositSummary depositSummary(Lease lease) {
        List<DepositTransaction> txns = deposits.findByLeaseIdOrderByTxnDateAscIdAsc(lease.getId());
        BigDecimal received = sum(txns, DepositTxnType.RECEIVED, DepositTxnType.TRANSFER_IN);
        BigDecimal refunded = sum(txns, DepositTxnType.REFUNDED);
        BigDecimal deducted = sum(txns, DepositTxnType.DEDUCTION, DepositTxnType.FORFEITED);
        BigDecimal adjusted = sum(txns, DepositTxnType.ADJUSTED_TO_RENT);
        BigDecimal held = txns.stream().map(DepositTransaction::signedAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pending = lease.isRunning() ? lease.getSecurityDeposit().subtract(received).max(BigDecimal.ZERO) : BigDecimal.ZERO;
        return new DepositSummary(lease.getId(), lease.getSecurityDeposit(), Money.nz(held), received, Money.nz(pending), refunded,
                deducted, adjusted, txns.stream().map(RentalMapper::deposit).toList());
    }

    private static BigDecimal sum(List<DepositTransaction> txns, DepositTxnType... types) {
        List<DepositTxnType> wanted = List.of(types);
        return Money.nz(txns.stream().filter(t -> wanted.contains(t.getType())).map(DepositTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    Lease lease(Long id) {
        return leases.findById(id).orElseThrow(() -> new ResourceNotFoundException("Lease", "id", id));
    }
}
