package com.devanshelectricals.inventory.sales;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ResourceNotFoundException;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.PartyRequest;
import com.devanshelectricals.inventory.dto.request.PaymentRequest;
import com.devanshelectricals.inventory.dto.response.SalesDtos.AccountEntryView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.AccountsSummary;
import com.devanshelectricals.inventory.dto.response.SalesDtos.PartyView;
import com.devanshelectricals.inventory.entity.AccountEntry;
import com.devanshelectricals.inventory.entity.Party;
import com.devanshelectricals.inventory.enums.AccountEntryType;
import com.devanshelectricals.inventory.enums.PartyType;
import com.devanshelectricals.inventory.enums.PaymentMode;
import com.devanshelectricals.inventory.repository.AccountEntryRepository;
import com.devanshelectricals.inventory.repository.PartyRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;

import static com.devanshelectricals.inventory.sales.BusinessClock.money;

/**
 * Customer accounts (udhaar / khata) and suppliers, with a running-balance
 * statement each. Every balance change goes through {@link #post}, which
 * locks the party row so the stored balance and each entry's balance-after
 * always agree.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class AccountService {

    private final PartyRepository parties;
    private final AccountEntryRepository entries;

    // ───────────────────────────────────────────────────────── parties

    public PartyView create(PartyType type, PartyRequest r, Long userId) {
        Party p = parties.save(apply(Party.builder().type(type).balance(BigDecimal.ZERO).active(true).build(), r));
        if (r.openingBalance() != null && r.openingBalance().signum() != 0) {
            post(p.getId(), AccountEntryType.OPENING_BALANCE, r.openingBalance(), BusinessClock.today(),
                    null, null, null, null, "Opening balance", userId);
        }
        log.info("{} account created: id={}, name={}", type, p.getId(), p.getName());
        return view(parties.findById(p.getId()).orElseThrow());
    }

    public PartyView update(PartyType type, Long id, PartyRequest r) {
        Party p = find(type, id);
        apply(p, r);
        if (r.active() != null) p.setActive(r.active());
        return view(parties.save(p));
    }

    /**
     * Removes a customer account or supplier. One with no account history is
     * deleted outright; one with history is hidden (its bills, purchases and
     * statement stay intact) — but only once its balance is settled.
     */
    public void delete(PartyType type, Long id) {
        Party p = find(type, id);
        if (!entries.existsByPartyId(id)) {
            parties.delete(p);
            log.info("{} id={} deleted", type, id);
            return;
        }
        if (money(p.getBalance()).signum() != 0) {
            throw new BadRequestException("Settle the balance of " + money(p.getBalance()).abs()
                    + " first (" + (p.getBalance().signum() > 0
                    ? (type == PartyType.CUSTOMER ? "the customer still owes it" : "you still owe it")
                    : "it is an advance") + "), then delete.");
        }
        p.setDeleted(true);
        p.setActive(false);
        parties.save(p);
        log.info("{} id={} removed (history kept)", type, id);
    }

    @Transactional(readOnly = true)
    public PartyView get(PartyType type, Long id) {
        return view(find(type, id));
    }

    @Transactional(readOnly = true)
    public PagedResponse<PartyView> search(PartyType type, String search, boolean dueOnly, boolean includeInactive, String sort, int page, int size) {
        Sort order = "balance".equalsIgnoreCase(sort)
                ? Sort.by(Sort.Direction.DESC, "balance").and(Sort.by("name"))
                : Sort.by("name");
        var result = parties.search(type, OfflineSaleService.likePattern(search), dueOnly, includeInactive, PageRequest.of(page, size, order));
        return OfflineSaleService.paged(result.map(AccountService::view));
    }

    @Transactional(readOnly = true)
    public PagedResponse<AccountEntryView> statement(PartyType type, Long id, int page, int size) {
        find(type, id);
        return OfflineSaleService.paged(entries.findByPartyIdOrderByIdDesc(id, PageRequest.of(page, size)).map(AccountService::view));
    }

    /** Customer paid money in (reduces what they owe), or the shop paid a supplier (reduces what the shop owes). */
    public AccountEntryView recordPayment(PartyType type, Long id, PaymentRequest r, Long userId) {
        find(type, id);
        AccountEntryType t = type == PartyType.CUSTOMER ? AccountEntryType.PAYMENT_RECEIVED : AccountEntryType.PAYMENT_MADE;
        return view(post(id, t, r.amount().negate(), r.date() != null ? r.date() : BusinessClock.today(),
                r.mode(), null, null, null, r.note(), userId));
    }

    @Transactional(readOnly = true)
    public AccountsSummary summary() {
        Object[] c = parties.balanceTotals(PartyType.CUSTOMER).stream().findFirst().orElse(new Object[3]);
        Object[] s = parties.balanceTotals(PartyType.SUPPLIER).stream().findFirst().orElse(new Object[3]);
        return new AccountsSummary(money(dec(c[0])), lng(c[1]), money(dec(c[2])).negate(),
                money(dec(s[0])), lng(s[1]), money(dec(s[2])).negate());
    }

    // ───────────────────────────────────────────────────────── ledger

    /**
     * Adds one statement line and moves the party's balance by {@code amount}
     * (signed). Must run inside the caller's transaction (bill, return,
     * purchase) so the ledger rolls back with it.
     */
    public AccountEntry post(Long partyId, AccountEntryType type, BigDecimal amount, LocalDate date, PaymentMode mode,
                             String refType, Long refId, String refNumber, String note, Long userId) {
        Party p = parties.findForUpdate(partyId).orElseThrow(() -> new ResourceNotFoundException("Account", "id", partyId));
        BigDecimal amt = money(amount);
        BigDecimal after = money(p.getBalance()).add(amt);
        p.setBalance(after);
        parties.save(p);
        return entries.save(AccountEntry.builder()
                .partyId(partyId)
                .type(type)
                .entryDate(date)
                .amount(amt)
                .balanceAfter(after)
                .paymentMode(mode != null ? mode.name() : null)
                .referenceType(refType)
                .referenceId(refId)
                .referenceNumber(refNumber)
                .note(note == null || note.isBlank() ? null : note.trim())
                .createdBy(userId)
                .build());
    }

    public Party requireActive(PartyType type, Long id) {
        Party p = find(type, id);
        if (!p.isActive()) {
            throw new BadRequestException((type == PartyType.CUSTOMER ? "Customer" : "Supplier") + " '" + p.getName() + "' is inactive");
        }
        return p;
    }

    /** Finds a supplier by exact name (any case), creating it if it doesn't exist yet. */
    public Party supplierByName(String name) {
        String n = name.trim();
        return parties.findActiveByName(PartyType.SUPPLIER, n).stream().findFirst()
                .orElseGet(() -> parties.save(Party.builder().type(PartyType.SUPPLIER).name(n).balance(BigDecimal.ZERO).active(true).build()));
    }

    // ───────────────────────────────────────────────────────── helpers

    private Party find(PartyType type, Long id) {
        return parties.findByIdAndType(id, type)
                .filter(p -> !Boolean.TRUE.equals(p.getDeleted()))
                .orElseThrow(() -> new ResourceNotFoundException(type == PartyType.CUSTOMER ? "Customer" : "Supplier", "id", id));
    }

    private static Party apply(Party p, PartyRequest r) {
        p.setName(r.name().trim());
        p.setPhone(blank(r.phone()));
        p.setEmail(blank(r.email()));
        p.setGstin(r.gstin() == null || r.gstin().isBlank() ? null : r.gstin().trim().toUpperCase(Locale.ROOT));
        p.setAddress(blank(r.address()));
        // The GSTIN's first two digits are the state code; use them when no code is given.
        p.setStateCode(blank(r.stateCode()) != null ? r.stateCode().trim() : p.getGstin() != null ? p.getGstin().substring(0, 2) : null);
        p.setCreditLimit(r.creditLimit());
        p.setNote(blank(r.note()));
        return p;
    }

    static PartyView view(Party p) {
        return new PartyView(p.getId(), p.getType().name(), p.getName(), p.getPhone(), p.getEmail(), p.getGstin(),
                p.getAddress(), p.getStateCode(), p.getCreditLimit(), p.getBalance(), p.getNote(), p.isActive(), p.getCreatedAt());
    }

    static AccountEntryView view(AccountEntry e) {
        return new AccountEntryView(e.getId(), e.getType().name(), e.getEntryDate(), e.getAmount(), e.getBalanceAfter(),
                e.getPaymentMode(), e.getReferenceType(), e.getReferenceId(), e.getReferenceNumber(), e.getNote(), e.getCreatedAt());
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static BigDecimal dec(Object o) {
        return o instanceof BigDecimal b ? b : o instanceof Number n ? BigDecimal.valueOf(n.doubleValue()) : BigDecimal.ZERO;
    }

    private static long lng(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }
}
