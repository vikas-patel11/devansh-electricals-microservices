package com.devanshelectricals.rental;

import com.devanshelectricals.common.exception.BadRequestException;
import com.devanshelectricals.common.exception.ConflictException;
import com.devanshelectricals.rental.config.RentalProperties;
import com.devanshelectricals.rental.controller.LeaseController;
import com.devanshelectricals.rental.controller.PropertyController;
import com.devanshelectricals.rental.dto.RentalRequests.*;
import com.devanshelectricals.rental.dto.RentalResponses.*;
import com.devanshelectricals.rental.entity.DepositTransaction;
import com.devanshelectricals.rental.enums.*;
import com.devanshelectricals.rental.event.RentalNotifier;
import com.devanshelectricals.rental.repository.DepositTransactionRepository;
import com.devanshelectricals.rental.repository.LeaseRepository;
import com.devanshelectricals.rental.repository.RentInvoiceRepository;
import com.devanshelectricals.rental.scheduler.RentalJobs;
import com.devanshelectricals.rental.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import jakarta.persistence.EntityManager;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.UUID;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end billing rules against real JPA queries (H2).
 */
@DataJpaTest(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@Import({RentalBillingFlowTest.Config.class, PropertyService.class, TenantService.class, LeaseService.class,
        BillingService.class, ReminderService.class, ReportService.class, LeaseLedger.class, RentalNotifier.class})
class RentalBillingFlowTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    static class MutableClock extends Clock {
        private final ZoneId zone = ZoneId.of("Asia/Kolkata");
        private Instant instant;

        void setDate(LocalDate date) {
            instant = date.atTime(10, 0).atZone(zone).toInstant();
        }

        @Override public ZoneId getZone() { return zone; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
        @Override public Instant instant() { return instant; }
    }

    @TestConfiguration
    static class Config {
        @Bean
        MutableClock clock() {
            MutableClock clock = new MutableClock();
            clock.setDate(TODAY);
            return clock;
        }

        @Bean
        RentalProperties rentalProperties() {
            return new RentalProperties("Asia/Kolkata", null, null);
        }
    }

    @MockitoBean
    KafkaTemplate<String, Object> kafkaTemplate;
    @MockitoSpyBean RentalNotifier notifier;

    @Autowired PropertyService properties;
    @Autowired TenantService tenants;
    @Autowired LeaseService leases;
    @Autowired BillingService billing;
    @Autowired ReportService reports;
    @Autowired ReminderService reminders;
    @Autowired RentInvoiceRepository invoiceRepo;
    @Autowired DepositTransactionRepository depositRepo;
    @Autowired LeaseRepository leaseRepo;
    @Autowired EntityManager entityManager;
    @Autowired MutableClock clock;

    Long unitId;
    Long tenantId;

    @BeforeEach
    void setUp() {
        clock.setDate(TODAY);
        var property = properties.createProperty(new PropertyRequest("Market Road Complex", PropertyCategory.COMMERCIAL,
                "Market Road", null, "Pune", "Maharashtra", "411001", null, null));
        unitId = properties.createUnit(new UnitRequest(property.id(), "G-12", UnitType.GALA, "Ground",
                new BigDecimal("450"), new BigDecimal("30000"), null, null, null)).id();
        tenantId = tenants.create(new TenantRequest("Shree Traders", "Ramesh", "9876543210", null, "shree@example.com",
                "abcde1234f", null, null, null, null)).id();
    }

    @Test
    void capabilityEndpointConfirmsPaymentTimingSupport() throws Exception {
        MockMvcBuilders.standaloneSetup(new LeaseController(leases, billing)).build()
                .perform(get("/api/rentals/leases/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rentDueTiming").value(true));
    }

    @Test
    void capabilityEndpointConfirmsOwnerUseSupport() throws Exception {
        MockMvcBuilders.standaloneSetup(new PropertyController(properties)).build()
                .perform(get("/api/rentals/units/capabilities"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ownerOccupied").value(true));
    }

    private LeaseRequest lease(LocalDate start, LocalDate end, String rent, boolean activate, String depositReceived, String opening) {
        return lease(start, end, rent, activate, depositReceived, opening, 5);
    }

    private LeaseRequest lease(LocalDate start, LocalDate end, String rent, boolean activate, String depositReceived, String opening, Integer dueDay) {
        return new LeaseRequest(unitId, tenantId, start, end, new BigDecimal(rent), new BigDecimal("100000"), dueDay, 0,
                LateFeeType.FLAT, new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, 12, false, null, 11, 30, true, null,
                activate, depositReceived == null ? null : new BigDecimal(depositReceived), null, PaymentMode.BANK_TRANSFER,
                opening == null ? null : new BigDecimal(opening), null, null, null, null, null, null);
    }

    private LeaseRequest withTiming(LeaseRequest r, RentDueTiming timing) {
        return new LeaseRequest(r.unitId(), r.tenantId(), r.startDate(), r.endDate(), r.monthlyRent(),
                r.securityDeposit(), r.rentDueDay(), r.graceDays(), r.lateFeeType(), r.lateFeeValue(),
                r.escalationPercent(), r.escalationAmount(), r.escalationIntervalMonths(), r.gstApplicable(),
                r.gstRatePercent(), r.lockInMonths(), r.noticePeriodDays(), r.remindersEnabled(), r.notes(),
                r.activate(), r.depositReceived(), r.depositReceivedOn(), r.depositMode(), r.openingBalance(),
                r.rentSchedule(), r.paidThrough(), r.paidOn(), r.paidMode(), r.historicalPayments(), timing);
    }

    private List<InvoiceResponse> invoicesOf(Long leaseId) {
        return billing.searchInvoices(null, false, leaseId, null, null, null, 0, 50).getContent();
    }

    private InvoiceResponse rentFor(Long leaseId, String month) {
        return invoicesOf(leaseId).stream().filter(i -> month.equals(i.periodMonth())).findFirst().orElseThrow();
    }

    private static void money(BigDecimal actual, String expected) {
        assertThat(actual).isEqualByComparingTo(expected);
    }

    @Test
    void historicalDepositWithUnknownDateCountsAsHeld() {
        LeaseResponse lease = leases.create(lease(TODAY, TODAY.plusMonths(11), "10000", true, null, null), "owner@test");
        depositRepo.saveAndFlush(DepositTransaction.builder()
                .lease(leaseRepo.getReferenceById(lease.id()))
                .type(DepositTxnType.RECEIVED)
                .amount(new BigDecimal("100000"))
                .mode(PaymentMode.UPI)
                .note("Historical receipt; date unknown")
                .build());
        entityManager.clear();

        DepositSummary summary = leases.deposit(lease.id());
        money(summary.held(), "100000");
        assertThat(summary.transactions()).singleElement().satisfies(txn -> {
            assertThat(txn.txnDate()).isNull();
            assertThat(txn.mode()).isEqualTo("UPI");
        });
        money(reports.dashboard().depositsHeld(), "100000");
    }

    @Test
    void electricityHistoryPersistsInEnteredOrderAndRejectsStaleEdits() {
        var empty = properties.electricityHistory(unitId);
        assertThat(empty.entries()).isEmpty();
        var first = new ElectricityHistoryItem(" CA-001 ", "Old holder", "New holder", null, null, null, null);
        var second = new ElectricityHistoryItem("CA-002", "New holder", "Current holder",
                LocalDate.of(2020, 3, 16), "Utility", null, null);
        var saved = properties.updateElectricityHistory(unitId, new ElectricityHistoryRequest(empty.version(), List.of(first, second), false));
        entityManager.flush();
        entityManager.clear();

        var loaded = properties.electricityHistory(unitId);
        assertThat(loaded.entries()).extracting(ElectricityHistoryItemResponse::accountNumber)
                .containsExactly("CA-001", "CA-002");
        assertThat(loaded.entries().get(0).changedOn()).isNull();
        assertThat(loaded.entries().get(1).changedOn()).isEqualTo(LocalDate.of(2020, 3, 16));
        assertThat(saved.version()).isGreaterThan(empty.version());
        assertThatThrownBy(() -> properties.updateElectricityHistory(unitId,
                new ElectricityHistoryRequest(empty.version(), List.of(), false)))
                .isInstanceOf(ConflictException.class);
        assertThat(properties.electricityHistory(unitId).entries()).hasSize(2);
        var reordered = properties.updateElectricityHistory(unitId,
                new ElectricityHistoryRequest(loaded.version(), List.of(second), false));
        entityManager.flush();
        entityManager.clear();
        assertThat(properties.electricityHistory(unitId).entries())
                .extracting(ElectricityHistoryItemResponse::accountNumber).containsExactly("CA-002");
        assertThat(reordered.version()).isGreaterThan(loaded.version());
        assertThat(properties.getUnit(unitId).unitNumber()).isEqualTo("G-12");
    }

    @Test
    void ownerUsedRoomHasHistoryButDoesNotCountAsRentalOccupancy() {
        var propertyId = properties.getUnit(unitId).propertyId();
        var room = properties.createUnit(new UnitRequest(propertyId, "Owner room", UnitType.ROOM, null,
                null, null, null, true, true));
        assertThat(room.status()).isEqualTo("OWNER_OCCUPIED");
        var history = properties.electricityHistory(room.id());
        properties.updateElectricityHistory(room.id(), new ElectricityHistoryRequest(history.version(),
                List.of(new ElectricityHistoryItem("ROOM-CA", null, "Owner", null, null, null, null)), false));
        entityManager.flush();
        entityManager.clear();
        assertThat(properties.electricityHistory(room.id()).entries()).hasSize(1);
        assertThat(reports.dashboard().totalUnits()).isEqualTo(1);
        assertThat(reports.dashboard().vacantUnits()).isEqualTo(1);
        assertThat(properties.listProperties().get(0).unitCount()).isEqualTo(1);
    }

    @Test
    void electricityBillsPersistWithTheirEntriesAndCanBeRemoved() {
        UUID entryId = UUID.randomUUID();
        byte[] pdf = "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var attachment = new ElectricityBillInput(null, "bill.pdf", "application/pdf", Base64.getEncoder().encodeToString(pdf));
        var entry = new ElectricityHistoryItem("CA-1", null, "Holder", null, null, entryId, List.of(attachment));
        var saved = properties.updateElectricityHistory(unitId, new ElectricityHistoryRequest(
                properties.electricityHistory(unitId).version(), List.of(entry), true));
        entityManager.flush();
        entityManager.clear();

        var loaded = properties.electricityHistory(unitId);
        var bill = loaded.entries().get(0).bills().get(0);
        assertThat(loaded.entries().get(0).entryId()).isEqualTo(entryId);
        assertThat(properties.electricityBill(unitId, bill.id())).isEqualTo(pdf);
        assertThat(saved.version()).isEqualTo(loaded.version());
        var withoutBill = new ElectricityHistoryItem("CA-1", null, "Holder", null, null, entryId, List.of());
        var updated = properties.updateElectricityHistory(unitId,
                new ElectricityHistoryRequest(loaded.version(), List.of(withoutBill), true));
        entityManager.flush();
        entityManager.clear();
        assertThat(updated.version()).isGreaterThan(loaded.version());
        assertThat(properties.electricityHistory(unitId).entries().get(0).bills()).isEmpty();
        assertThatThrownBy(() -> properties.electricityBill(unitId, bill.id()))
                .isInstanceOf(com.devanshelectricals.common.exception.ResourceNotFoundException.class);
    }

    @Test
    void invalidElectricityBillIsRejectedWithoutReplacingHistory() {
        var before = properties.electricityHistory(unitId);
        var invalid = new ElectricityBillInput(null, "bill.pdf", "application/pdf",
                Base64.getEncoder().encodeToString("not a pdf".getBytes(java.nio.charset.StandardCharsets.US_ASCII)));
        var entry = new ElectricityHistoryItem("CA-1", null, "Holder", null, null, UUID.randomUUID(), List.of(invalid));
        assertThatThrownBy(() -> properties.updateElectricityHistory(unitId,
                new ElectricityHistoryRequest(before.version(), List.of(entry), true)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("PDF");
        assertThat(properties.electricityHistory(unitId).entries()).isEmpty();
    }

    @Test
    void billStaysWithItsEntryWhenHistoryIsReordered() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        byte[] pdf = "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        var first = new ElectricityHistoryItem("CA-1", null, "First", null, null, firstId,
                List.of(new ElectricityBillInput(null, "old.pdf", "application/pdf", Base64.getEncoder().encodeToString(pdf))));
        var second = new ElectricityHistoryItem("CA-2", null, "Second", null, null, secondId, List.of());
        var saved = properties.updateElectricityHistory(unitId, new ElectricityHistoryRequest(
                properties.electricityHistory(unitId).version(), List.of(first, second), true));
        var billId = saved.entries().get(0).bills().get(0).id();
        var retained = new ElectricityHistoryItem("CA-1", null, "First", null, null, firstId,
                List.of(new ElectricityBillInput(billId, null, null, null)));
        properties.updateElectricityHistory(unitId, new ElectricityHistoryRequest(saved.version(), List.of(second, retained), true));
        entityManager.flush();
        entityManager.clear();
        var loaded = properties.electricityHistory(unitId);
        assertThat(loaded.entries().get(0).bills()).isEmpty();
        assertThat(loaded.entries().get(1).bills()).extracting(ElectricityBillResponse::id).containsExactly(billId);
        assertThat(properties.electricityBill(unitId, billId)).isEqualTo(pdf);
        assertThatThrownBy(() -> properties.updateElectricityHistory(unitId,
                new ElectricityHistoryRequest(loaded.version(), List.of(), false)))
                .isInstanceOf(ConflictException.class).hasMessageContaining("Update the app");
    }

    @Test
    void billCanBeSavedAndDownloadedThroughHttp() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new PropertyController(properties)).build();
        byte[] pdf = "%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        String payload = """
                {"version":%d,"billUploads":true,"entries":[{"accountNumber":"CA-1","entryId":"%s",
                "bills":[{"fileName":"bill.pdf","contentType":"application/pdf","data":"%s"}]}]}
                """.formatted(properties.electricityHistory(unitId).version(), UUID.randomUUID(),
                Base64.getEncoder().encodeToString(pdf));
        String response = mvc.perform(put("/api/rentals/units/{id}/electricity-history", unitId)
                        .contentType("application/json").content(payload))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.billUploads").value(true))
                .andReturn().getResponse().getContentAsString();
        String billId = new ObjectMapper().readTree(response).path("data").path("entries").get(0).path("bills").get(0).path("id").asText();
        mvc.perform(get("/api/rentals/units/{id}/electricity-bills/{billId}", unitId, billId))
                .andExpect(status().isOk()).andExpect(content().contentType("application/octet-stream"))
                .andExpect(header().string("Content-Disposition", "attachment")).andExpect(content().bytes(pdf));
    }

    @Test
    void ownerUsedRoomCannotHaveLeaseAndDraftCannotBeActivatedAfterConversion() {
        var draft = leases.create(lease(TODAY, TODAY.plusMonths(11), "10000", false, null, null), "owner@test");
        properties.setUnitStatus(unitId, UnitStatus.OWNER_OCCUPIED);
        assertThatThrownBy(() -> leases.activate(draft.id())).isInstanceOf(BadRequestException.class)
                .hasMessageContaining("owner use");
        assertThatThrownBy(() -> leases.create(lease(TODAY, TODAY.plusMonths(11), "10000", false, null, null), "owner@test"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("owner use");
    }

    @Test
    void runningLeaseCannotBeMarkedForOwnerUse() {
        leases.create(lease(TODAY, TODAY.plusMonths(11), "10000", true, null, null), "owner@test");
        var unit = properties.getUnit(unitId);
        assertThatThrownBy(() -> properties.updateUnit(unitId, new UnitRequest(unit.propertyId(), unit.unitNumber(),
                UnitType.GALA, unit.floor(), unit.areaSqFt(), unit.expectedRent(), unit.notes(), true, true)))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("running lease");
    }

    @Test
    void fullLifecycle_cycleBillingAllocationAdvanceVoidLateFeeNoticeDepositClose() {
        LeaseResponse l = leases.create(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 30), "31000", true, "100000", "5000"), "owner@test");
        assertThat(l.status()).isEqualTo("ACTIVE");
        assertThat(l.leaseNumber()).startsWith("LSE-");
        assertThat(properties.getUnit(unitId).status()).isEqualTo("OCCUPIED");
        money(l.depositHeld(), "100000");

        // The entire cycle is billed when it starts, even though it ends next month.
        InvoiceResponse dec = rentFor(l.id(), "2026-12");
        money(dec.baseAmount(), "31000");
        assertThat(dec.periodStart()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(dec.periodEnd()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(dec.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(dec.status()).isEqualTo("DUE");
        InvoiceResponse opening = invoicesOf(l.id()).stream().filter(i -> "CHARGE".equals(i.type())).findFirst().orElseThrow();
        money(opening.totalAmount(), "5000");
        money(leases.get(l.id()).outstanding(), "36000");

        // 39,000 received: settles the opening balance and Dec rent, 3,000 left as advance.
        PaymentResponse pay = billing.recordPayment(new PaymentRequest(l.id(), null, new BigDecimal("39000"), PaymentMode.UPI, null, "UPI123", null), "owner@test");
        assertThat(pay.receiptNumber()).startsWith("RR-2026-");
        assertThat(pay.allocations()).hasSize(2);
        money(pay.advance(), "3000");
        assertThat(billing.getInvoice(dec.id()).status()).isEqualTo("PAID");

        // January invoice uses the advance automatically.
        clock.setDate(LocalDate.of(2027, 1, 10));
        GenerateResult jan = billing.generateForMonth(YearMonth.of(2027, 1));
        assertThat(jan.created()).isEqualTo(1);
        InvoiceResponse janInv = rentFor(l.id(), "2027-01");
        money(janInv.baseAmount(), "31000");
        money(janInv.paidAmount(), "3000");
        assertThat(janInv.status()).isEqualTo("PARTIALLY_PAID");
        // Idempotent: a second run creates nothing.
        assertThat(billing.generateForMonth(YearMonth.of(2027, 1)).created()).isZero();

        // Void the payment: everything it paid reopens, the advance disappears.
        clock.setDate(LocalDate.of(2027, 1, 11));
        billing.voidPayment(pay.id(), "Entered twice");
        assertThat(billing.getInvoice(dec.id()).status()).isEqualTo("OVERDUE");
        money(billing.getInvoice(janInv.id()).paidAmount(), "0");
        money(leases.get(l.id()).advance(), "0");

        // Overdue job adds the flat late fee once.
        billing.markOverdue(LocalDate.of(2027, 1, 11));
        billing.markOverdue(LocalDate.of(2027, 1, 11));
        InvoiceResponse decLate = billing.getInvoice(dec.id());
        money(decLate.lateFee(), "500");
        money(decLate.totalAmount(), "31500");

        // Notice during an already-started cycle leaves its full invoice unchanged.
        leases.giveNotice(l.id(), new NoticeRequest(TODAY, LocalDate.of(2027, 1, 15), null));
        assertThat(properties.getUnit(unitId).status()).isEqualTo("NOTICE_PERIOD");
        InvoiceResponse janFinal = rentFor(l.id(), "2027-01");
        money(janFinal.baseAmount(), "31000");
        assertThat(janFinal.id()).isEqualTo(janInv.id());

        // The deposit first settles the older opening balance, then December's rent and late fee.
        DepositSummary dep = leases.addDepositTransaction(l.id(), new DepositTxnRequest(DepositTxnType.ADJUSTED_TO_RENT,
                new BigDecimal("36500"), TODAY, null, null, null), "owner@test");
        money(dep.held(), "63500");
        assertThat(billing.getInvoice(dec.id()).status()).isEqualTo("PAID");
        assertThatThrownBy(() -> leases.addDepositTransaction(l.id(), new DepositTxnRequest(DepositTxnType.REFUNDED,
                new BigDecimal("80000"), TODAY, PaymentMode.CASH, null, null), "owner@test"))
                .isInstanceOf(BadRequestException.class);

        // Statement balance matches the outstanding January rent.
        LeaseStatement st = billing.statement(l.id());
        money(st.closingBalance(), "31000");
        money(leases.get(l.id()).outstanding(), "31000");

        // Close early → TERMINATED, unit free, dues remain.
        LeaseResponse closed = leases.close(l.id(), new CloseLeaseRequest(LocalDate.of(2027, 1, 15), "Moved out"));
        assertThat(closed.status()).isEqualTo("TERMINATED");
        assertThat(properties.getUnit(unitId).status()).isEqualTo("VACANT");
        money(closed.outstanding(), "31000");

        // Reports run over the same data.
        var dash = reports.dashboard();
        money(dash.outstanding(), "31000");
        money(dash.depositsHeld(), "63500");
        var aging = reports.outstanding();
        money(aging.total(), "31000");
        assertThat(reports.collections(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)).byMode()).containsKey("DEPOSIT_ADJUSTMENT");
        assertThat(reports.depositReport().rows()).hasSize(1);
        assertThat(reports.unitIncome(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31)).rows()).isNotEmpty();
        assertThat(reminders.run(TODAY)).isNotNull();
    }

    @Test
    void escalationAppliesOnScheduleAndStopsAtLeaseEnd() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2025, 12, 1), LocalDate.of(2028, 11, 30),
                new BigDecimal("10000"), BigDecimal.ZERO, 5, 3, LateFeeType.NONE, null, new BigDecimal("10"), BigDecimal.ZERO, 12,
                true, new BigDecimal("18"), null, null, null, null, true, null, null, null, null, null, null, null, null, null, null);
        LeaseResponse l = leases.create(req, "owner@test");
        assertThat(l.nextEscalationDate()).isEqualTo(LocalDate.of(2027, 12, 1));

        // GST on rent: 18% of 10,000.
        InvoiceResponse dec = rentFor(l.id(), "2026-12");
        money(dec.gstAmount(), "1800");
        money(dec.totalAmount(), "11800");

        leases.applyDueRentChanges(LocalDate.of(2027, 12, 1));
        LeaseResponse after = leases.get(l.id());
        money(after.monthlyRent(), "11000");
        assertThat(after.nextEscalationDate()).isNull();
        assertThat(leases.rentChanges(l.id())).hasSize(1);
    }

    @Test
    void renewalCarriesDepositAndPaymentsSettleOldDues() {
        LeaseResponse old = leases.create(lease(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31), "20000", true, "50000", null), "owner@test");
        money(rentFor(old.id(), "2026-12").balance(), "20000");

        LeaseResponse renewed = leases.renew(old.id(), new RenewLeaseRequest(null, LocalDate.of(2027, 12, 31),
                new BigDecimal("22000"), null, null, null, null, true, null));
        assertThat(renewed.startDate()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(renewed.renewedFromLeaseId()).isEqualTo(old.id());
        assertThat(leases.get(old.id()).status()).isEqualTo("RENEWED");
        money(renewed.depositHeld(), "50000");
        money(leases.get(old.id()).depositHeld(), "0");
        assertThat(properties.getUnit(unitId).status()).isEqualTo("OCCUPIED");

        // A payment recorded on the new lease pays the December rent left on the old one.
        billing.recordPayment(new PaymentRequest(renewed.id(), null, new BigDecimal("20000"), PaymentMode.CASH, null, null, null), "owner@test");
        money(leases.get(old.id()).outstanding(), "0");

        // Only one running lease per unit.
        assertThatThrownBy(() -> leases.create(lease(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 30), "1000", true, null, null), "owner@test"))
                .hasMessageContaining("already has a running lease");
    }

    @Test
    void draftLeaseCannotTakePaymentsAndCancelledMonthCanBeReRaised() {
        LeaseResponse draft = leases.create(lease(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 11, 30), "15000", false, null, null), "owner@test");
        assertThat(draft.status()).isEqualTo("DRAFT");
        assertThatThrownBy(() -> billing.recordPayment(new PaymentRequest(draft.id(), null, BigDecimal.TEN, PaymentMode.CASH, null, null, null), "x"))
                .isInstanceOf(BadRequestException.class);

        leases.activate(draft.id());
        InvoiceResponse dec = rentFor(draft.id(), "2026-12");
        billing.cancel(dec.id(), "Wrong rent");
        assertThat(billing.generateForMonth(YearMonth.of(2026, 12)).created()).isEqualTo(1);
        assertThat(invoiceRepo.findAll().stream().filter(i -> "2026-12".equals(i.getPeriodMonth())).count()).isEqualTo(1);
    }

    @Test
    void historicalCyclesArePaidSilentlyAndOpeningBalanceStaysDue() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 12, 31),
                new BigDecimal("31000"), BigDecimal.ZERO, 5, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, true, null, true, null, null, null, new BigDecimal("5000"),
                List.of(new RentStepRequest(null, LocalDate.of(2026, 11, 16), new BigDecimal("62000"), "Revision"),
                        new RentStepRequest(null, LocalDate.of(2027, 3, 1), new BigDecimal("65000"), null)),
                "2026-12", TODAY, PaymentMode.UPI, null, null);
        LeaseResponse result = leases.create(req, "owner@test");
        money(rentFor(result.id(), "2026-10").baseAmount(), "31000");
        money(rentFor(result.id(), "2026-11").baseAmount(), "31000");
        money(rentFor(result.id(), "2026-12").baseAmount(), "62000");
        assertThat(invoicesOf(result.id()).stream().filter(i -> "RENT".equals(i.type())))
                .allSatisfy(i -> assertThat(i.status()).isEqualTo("PAID"));
        money(result.monthlyRent(), "62000");
        money(result.outstanding(), "5000");
        var payments = billing.searchPayments(result.id(), null, null, null, false, 0, 10).getContent();
        assertThat(payments).hasSize(1);
        money(payments.get(0).amount(), "124000");
        assertThat(billing.getPayment(payments.get(0).id()).allocations()).hasSize(3);
        verify(notifier, never()).notifyTenant(any(), eq("RENT_PAYMENT_RECEIVED"), anyMap());
        verify(notifier, times(1)).notifyTenant(any(), eq("RENT_INVOICE_ISSUED"), anyMap());
    }

    @Test
    void futureRentStepsCanBeEditedAndDeletedButAppliedStepsCannot() {
        LeaseResponse lease = leases.create(lease(LocalDate.of(2026, 12, 1), LocalDate.of(2027, 12, 31), "31000", true, null, null), "owner@test");
        RentChangeResponse first = leases.scheduleRentChange(lease.id(), new RentChangeRequest(LocalDate.of(2027, 1, 16), new BigDecimal("62000"), null));
        RentChangeResponse second = leases.scheduleRentChange(lease.id(), new RentChangeRequest(LocalDate.of(2027, 3, 1), new BigDecimal("70000"), null));
        leases.updateRentChange(lease.id(), first.id(), new RentChangeRequest(LocalDate.of(2027, 1, 16), new BigDecimal("65000"), "Updated"));
        assertThat(leases.rentChanges(lease.id()).stream().filter(c -> c.id().equals(second.id())).findFirst().orElseThrow().oldRent()).isEqualByComparingTo("65000");
        assertThatThrownBy(() -> leases.scheduleRentChange(lease.id(), new RentChangeRequest(LocalDate.of(2027, 1, 16), BigDecimal.TEN, null)))
                .isInstanceOf(BadRequestException.class);
        leases.deleteRentChange(lease.id(), second.id());
        clock.setDate(LocalDate.of(2027, 1, 1));
        billing.generateForMonth(YearMonth.of(2027, 1));
        money(rentFor(lease.id(), "2027-01").baseAmount(), "31000");
        clock.setDate(LocalDate.of(2027, 1, 16));
        leases.applyDueRentChanges(LocalDate.of(2027, 1, 16));
        assertThatThrownBy(() -> leases.deleteRentChange(lease.id(), first.id())).isInstanceOf(BadRequestException.class);
        clock.setDate(LocalDate.of(2027, 2, 1));
        billing.generateForMonth(YearMonth.of(2027, 2));
        money(rentFor(lease.id(), "2027-02").baseAmount(), "65000");
    }

    @Test
    void leaseEditUpdatesScheduleWithoutResettingOtherTerms() {
        LocalDate start = LocalDate.of(2026, 12, 1);
        LocalDate end = LocalDate.of(2027, 12, 31);
        LeaseResponse created = leases.create(lease(start, end, "31000", true, null, null), "owner@test");
        LeaseRequest edit = new LeaseRequest(unitId, tenantId, start, end, new BigDecimal("31000"), new BigDecimal("100000"), 5, 0,
                LateFeeType.FLAT, new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO, 12, false, new BigDecimal("18"),
                11, 30, true, null, null, null, null, null, null,
                List.of(new RentStepRequest(null, LocalDate.of(2027, 2, 1), new BigDecimal("34000"), null)),
                null, null, null, null, null);
        LeaseResponse updated = leases.update(created.id(), edit);
        assertThat(updated.lateFeeType()).isEqualTo("FLAT");
        money(updated.lateFeeValue(), "500");
        assertThat(leases.rentChanges(created.id())).hasSize(1);
        money(leases.rentChanges(created.id()).get(0).newRent(), "34000");
    }

    @Test
    void rejectsFuturePaidThroughAndDepositAdjustmentMode() {
        LeaseRequest future = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 12, 31),
                new BigDecimal("31000"), BigDecimal.ZERO, 5, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null, null,
                "2027-01", TODAY, PaymentMode.UPI, null, null);
        assertThatThrownBy(() -> leases.create(future, "owner@test")).isInstanceOf(BadRequestException.class);
        LeaseRequest invalidMode = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 12, 31),
                new BigDecimal("31000"), BigDecimal.ZERO, 5, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null, null,
                "2026-12", TODAY, PaymentMode.DEPOSIT_ADJUSTMENT, null, null);
        assertThatThrownBy(() -> leases.create(invalidMode, "owner@test")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void historicalPaymentsAreAllocatedToTheirMonthsAndUnpaidRentRemainsDue() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 12, 31),
                new BigDecimal("31000"), BigDecimal.ZERO, 1, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, true, null, true, null, null, null, new BigDecimal("5000"), null,
                null, null, null, List.of(
                new HistoricalRentPaymentRequest("2026-10", new BigDecimal("20000"), LocalDate.of(2026, 10, 1), PaymentMode.CASH),
                new HistoricalRentPaymentRequest("2026-10", new BigDecimal("11000"), LocalDate.of(2026, 10, 15), PaymentMode.UPI),
                new HistoricalRentPaymentRequest("2026-11", new BigDecimal("12000"), LocalDate.of(2026, 11, 1), PaymentMode.BANK_TRANSFER)), null);

        LeaseResponse created = leases.create(req, "owner@test");
        assertThat(rentFor(created.id(), "2026-10").status()).isEqualTo("PAID");
        money(rentFor(created.id(), "2026-11").balance(), "19000");
        money(rentFor(created.id(), "2026-12").balance(), "31000");
        money(created.outstanding(), "55000");
        var payments = billing.searchPayments(created.id(), null, null, null, false, 0, 10).getContent();
        assertThat(payments).hasSize(3);
        assertThat(payments).anySatisfy(p -> {
            money(p.amount(), "12000");
            assertThat(p.receivedOn()).isEqualTo(LocalDate.of(2026, 11, 1));
            assertThat(p.mode()).isEqualTo("BANK_TRANSFER");
        });
        for (PaymentResponse payment : payments) {
            assertThat(billing.getPayment(payment.id()).allocations()).hasSize(1);
        }
        verify(notifier, never()).notifyTenant(any(), eq("RENT_PAYMENT_RECEIVED"), anyMap());
        verify(notifier, times(2)).notifyTenant(any(), eq("RENT_INVOICE_ISSUED"), anyMap());
    }

    @Test
    void rejectsHistoricalPaymentsAboveTheirMonthBalance() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 12, 31),
                new BigDecimal("31000"), BigDecimal.ZERO, 1, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null, null, null, null, null,
                List.of(new HistoricalRentPaymentRequest("2026-10", new BigDecimal("20000"), TODAY, PaymentMode.UPI),
                        new HistoricalRentPaymentRequest("2026-10", new BigDecimal("11001"), TODAY, PaymentMode.CASH)), null);
        assertThatThrownBy(() -> leases.create(req, "owner@test"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("exceeds the remaining rent");
    }

    @Test
    void cyclesStartOnLeaseDayAndMidCycleChangesApplyAtNextStart() {
        clock.setDate(LocalDate.of(2026, 12, 9));
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 30),
                new BigDecimal("12600"), BigDecimal.ZERO, 5, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null,
                List.of(new RentStepRequest(null, LocalDate.of(2026, 11, 15), new BigDecimal("15000"), null),
                        new RentStepRequest(null, LocalDate.of(2026, 12, 15), new BigDecimal("18000"), null)),
                null, null, null, List.of(), null);
        LeaseResponse created = leases.create(req, "owner@test");
        InvoiceResponse nov = rentFor(created.id(), "2026-11");
        money(nov.baseAmount(), "12600");
        assertThat(nov.periodStart()).isEqualTo(LocalDate.of(2026, 11, 10));
        assertThat(nov.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(nov.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(billing.generateForMonth(YearMonth.of(2026, 12)).created()).isZero();
        assertThat(billing.generateForCurrentCycles().created()).isZero();
        assertThat(invoicesOf(created.id())).hasSize(1);

        clock.setDate(LocalDate.of(2026, 12, 10));
        assertThat(billing.generateForCurrentCycles().created()).isEqualTo(1);
        InvoiceResponse dec = rentFor(created.id(), "2026-12");
        money(dec.baseAmount(), "15000");
        assertThat(dec.periodStart()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(dec.periodEnd()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(dec.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(billing.generateForCurrentCycles().created()).isZero();

        clock.setDate(LocalDate.of(2027, 1, 10));
        assertThat(billing.generateForCurrentCycles().created()).isEqualTo(1);
        money(rentFor(created.id(), "2027-01").baseAmount(), "18000");
    }

    @Test
    void lateMonthCycleUsesMonthContainingMostDaysAndIsDueTheFollowingDay() {
        clock.setDate(LocalDate.of(2026, 12, 25));
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 11, 26), LocalDate.of(2027, 11, 25),
                "13000", true, null, null), "owner@test");
        InvoiceResponse december = rentFor(created.id(), "2026-11");
        assertThat(december.description()).contains("Rent for Dec 2026");
        assertThat(december.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(december.dueDate()).isEqualTo(LocalDate.of(2026, 12, 26));
        clock.setDate(LocalDate.of(2026, 12, 26));
        billing.generateForCurrentCycles();
        assertThat(rentFor(created.id(), "2026-12").description()).contains("Rent for Jan 2027");
    }

    @Test
    void equalDaysUseStartMonthForRentLabel() {
        clock.setDate(LocalDate.of(2026, 12, 15));
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 11, 16), LocalDate.of(2027, 11, 15),
                "13000", true, null, null), "owner@test");
        assertThat(rentFor(created.id(), "2026-11").description()).contains("Rent for Nov 2026");
    }

    @Test
    void existingCalendarInvoiceRemainsUnchangedAndNextCycleStartsOnLeaseDay() {
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 30),
                "12600", true, null, null, null), "owner@test");
        InvoiceResponse original = rentFor(created.id(), "2026-12");
        var legacy = invoiceRepo.findById(original.id()).orElseThrow();
        legacy.setPeriodStart(LocalDate.of(2026, 12, 1));
        legacy.setPeriodEnd(LocalDate.of(2026, 12, 31));
        legacy.setBaseAmount(new BigDecimal("8820"));
        legacy.recalculateTotal();
        invoiceRepo.saveAndFlush(legacy);

        assertThat(billing.generateForMonth(YearMonth.of(2026, 12)).created()).isZero();
        clock.setDate(LocalDate.of(2027, 1, 10));
        assertThat(billing.generateForCurrentCycles().created()).isEqualTo(1);
        InvoiceResponse unchanged = billing.getInvoice(original.id());
        money(unchanged.baseAmount(), "8820");
        assertThat(unchanged.periodStart()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(unchanged.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 31));
        InvoiceResponse next = rentFor(created.id(), "2027-01");
        money(next.baseAmount(), "12600");
        assertThat(next.periodStart()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(next.periodEnd()).isEqualTo(LocalDate.of(2027, 2, 9));
    }

    @Test
    void overlappingLegacyInvoiceBlocksNewCycleInsteadOfDoubleBilling() {
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 30),
                "12600", true, null, null, null), "owner@test");
        InvoiceResponse original = rentFor(created.id(), "2026-12");
        var legacy = invoiceRepo.findById(original.id()).orElseThrow();
        legacy.setPeriodEnd(LocalDate.of(2027, 1, 15));
        invoiceRepo.saveAndFlush(legacy);
        clock.setDate(LocalDate.of(2027, 1, 10));
        GenerateResult result = billing.generateForCurrentCycles();
        assertThat(result.created()).isZero();
        assertThat(result.failed()).isEqualTo(1);
        assertThat(invoicesOf(created.id())).hasSize(1);
        assertThat(billing.getInvoice(original.id()).periodEnd()).isEqualTo(LocalDate.of(2027, 1, 15));
    }

    @Test
    void dailyBillingReportsInvoiceFailuresWithoutSkippingOverdueStep() {
        LeaseService leaseService = mock(LeaseService.class);
        BillingService billingService = mock(BillingService.class);
        ReminderService reminderService = mock(ReminderService.class);
        when(billingService.generateForCurrentCycles()).thenReturn(new GenerateResult("2026-12", 0, 0, 1));
        RentalJobs jobs = new RentalJobs(leaseService, billingService, reminderService, clock);
        assertThatThrownBy(jobs::billing).isInstanceOf(IllegalStateException.class).hasMessageContaining("incomplete");
        verify(billingService).markOverdue(TODAY);
    }

    @Test
    void activationAndDailyBillingCatchUpTheCycleStartedLastMonth() {
        clock.setDate(LocalDate.of(2026, 12, 9));
        LeaseResponse draft = leases.create(lease(LocalDate.of(2026, 11, 10), LocalDate.of(2027, 11, 30),
                "12600", false, null, null, null), "owner@test");
        leases.activate(draft.id());
        InvoiceResponse nov = rentFor(draft.id(), "2026-11");
        money(nov.baseAmount(), "12600");
        assertThat(nov.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 9));
        billing.cancel(nov.id(), "Recreate cycle");
        assertThat(billing.generateForCurrentCycles().created()).isEqualTo(1);
        money(rentFor(draft.id(), "2026-11").baseAmount(), "12600");
    }

    @Test
    void finalCycleIsChargedInFullAndUnstartedCyclesCannotBePaidThrough() {
        LeaseRequest futurePayment = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 15),
                new BigDecimal("12600"), BigDecimal.ZERO, null, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null, null,
                "2026-12", TODAY, PaymentMode.UPI, null, null);
        assertThatThrownBy(() -> leases.create(futurePayment, "owner@test"))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("has not started");

        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 31),
                "12600", true, null, null, null), "owner@test");
        InvoiceResponse last = rentFor(created.id(), "2026-12");
        money(last.baseAmount(), "12600");
        assertThat(last.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(last.dueDate()).isEqualTo(LocalDate.of(2027, 1, 1));
        leases.giveNotice(created.id(), new NoticeRequest(TODAY, LocalDate.of(2026, 12, 25), null));
        money(billing.getInvoice(last.id()).baseAmount(), "12600");
        assertThat(billing.getInvoice(last.id()).status()).isNotEqualTo("CANCELLED");
        assertThat(billing.getInvoice(last.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 1));
        leases.close(created.id(), new CloseLeaseRequest(LocalDate.of(2026, 12, 25), "Moved out"));
        money(billing.getInvoice(last.id()).baseAmount(), "12600");
        assertThat(billing.getInvoice(last.id()).periodEnd()).isEqualTo(LocalDate.of(2026, 12, 25));
        assertThat(billing.getInvoice(last.id()).dueDate()).isEqualTo(LocalDate.of(2026, 12, 26));
    }

    @Test
    void graceAppliesAfterCycleEndAndCurrentCycleIsNotOverdue() {
        clock.setDate(LocalDate.of(2026, 12, 14));
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 11, 10), LocalDate.of(2027, 10, 9),
                new BigDecimal("12600"), BigDecimal.ZERO, 10, 5, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, false, null, true, null, null, null, null, null,
                null, null, null, List.of(), null);
        LeaseResponse created = leases.create(req, "owner@test");
        InvoiceResponse nov = rentFor(created.id(), "2026-11");
        InvoiceResponse dec = rentFor(created.id(), "2026-12");
        money(nov.baseAmount(), "12600");
        money(dec.baseAmount(), "12600");
        assertThat(nov.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(nov.status()).isEqualTo("DUE");
        assertThat(dec.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(dec.status()).isEqualTo("DUE");
        billing.markOverdue(LocalDate.of(2026, 12, 14));
        assertThat(billing.getInvoice(nov.id()).status()).isEqualTo("DUE");
        clock.setDate(LocalDate.of(2026, 12, 15));
        billing.markOverdue(LocalDate.of(2026, 12, 15));
        assertThat(billing.getInvoice(nov.id()).status()).isEqualTo("DUE");
        clock.setDate(LocalDate.of(2026, 12, 16));
        billing.markOverdue(LocalDate.of(2026, 12, 16));
        assertThat(billing.getInvoice(nov.id()).status()).isEqualTo("OVERDUE");
        clock.setDate(LocalDate.of(2026, 12, 25));
        LeaseResponse current = leases.get(created.id());
        money(current.outstanding(), "25200");
        money(current.overdue(), "12600");
    }

    @Test
    void advanceRentIsDueAtCycleStartAndRemainsDueAtStartOnMoveOut() {
        clock.setDate(LocalDate.of(2026, 12, 10));
        LeaseRequest req = withTiming(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 9),
                "12600", true, null, null), RentDueTiming.CYCLE_START);
        LeaseResponse created = leases.create(req, "owner@test");
        assertThat(created.rentDueTiming()).isEqualTo("CYCLE_START");
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        assertThat(invoice.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(invoice.periodEnd()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(invoice.status()).isEqualTo("DUE");
        billing.recordPayment(new PaymentRequest(created.id(), invoice.id(), new BigDecimal("5000"),
                PaymentMode.UPI, LocalDate.of(2026, 12, 10), null, null), "owner@test");
        clock.setDate(TODAY);
        leases.close(created.id(), new CloseLeaseRequest(TODAY, "Moved out"));
        InvoiceResponse finalInvoice = billing.getInvoice(invoice.id());
        assertThat(finalInvoice.periodEnd()).isEqualTo(TODAY);
        assertThat(finalInvoice.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        money(finalInvoice.baseAmount(), "12600");
        money(finalInvoice.paidAmount(), "5000");
    }

    @Test
    void advanceCurrentCyclePaymentCanBeRecordedDuringLeaseCreation() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 9),
                new BigDecimal("12600"), BigDecimal.ZERO, null, 0, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 0, 30, true, null, true, null, null, null, null, null, null, null, null,
                List.of(new HistoricalRentPaymentRequest("2026-12", new BigDecimal("12600"),
                        LocalDate.of(2026, 12, 10), PaymentMode.UPI)), RentDueTiming.CYCLE_START);
        LeaseResponse created = leases.create(req, "owner@test");
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        assertThat(invoice.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        assertThat(invoice.status()).isEqualTo("PAID");
        money(created.outstanding(), "0");
        assertThat(billing.searchPayments(created.id(), null, null, null, false, 0, 10).getContent())
                .singleElement().satisfies(payment -> {
                    money(payment.amount(), "12600");
                    assertThat(payment.mode()).isEqualTo("UPI");
                });
    }

    @Test
    void changingPaymentTimingOnlyAffectsNewInvoicesAndIsPreservedOnOmission() {
        clock.setDate(LocalDate.of(2026, 12, 10));
        LeaseRequest original = lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 9),
                "12600", true, null, null);
        LeaseResponse created = leases.create(original, "owner@test");
        InvoiceResponse december = rentFor(created.id(), "2026-12");
        assertThat(created.rentDueTiming()).isEqualTo("CYCLE_END");
        assertThat(december.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        leases.update(created.id(), withTiming(original, RentDueTiming.CYCLE_START));
        assertThat(leases.update(created.id(), original).rentDueTiming()).isEqualTo("CYCLE_START");
        assertThat(billing.getInvoice(december.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        clock.setDate(LocalDate.of(2027, 1, 10));
        billing.generateForCurrentCycles();
        InvoiceResponse january = rentFor(created.id(), "2027-01");
        assertThat(january.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        leases.update(created.id(), withTiming(original, RentDueTiming.CYCLE_END));
        clock.setDate(LocalDate.of(2027, 1, 20));
        leases.close(created.id(), new CloseLeaseRequest(LocalDate.of(2027, 1, 20), "Moved out"));
        assertThat(billing.getInvoice(january.id()).periodEnd()).isEqualTo(LocalDate.of(2027, 1, 20));
        assertThat(billing.getInvoice(january.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        assertThat(billing.getInvoice(december.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void changingTimingDoesNotRewriteLegacyAdvanceDatedInvoiceOnMoveOut() {
        LeaseRequest req = lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 9),
                "12600", true, null, null);
        LeaseResponse created = leases.create(req, "owner@test");
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        var stored = invoiceRepo.findById(invoice.id()).orElseThrow();
        stored.setRentDueTiming(null);
        stored.setDueDate(LocalDate.of(2026, 12, 10));
        invoiceRepo.saveAndFlush(stored);
        leases.update(created.id(), withTiming(req, RentDueTiming.CYCLE_START));
        leases.close(created.id(), new CloseLeaseRequest(TODAY, "Moved out"));
        assertThat(billing.getInvoice(invoice.id()).periodEnd()).isEqualTo(LocalDate.of(2027, 1, 9));
        assertThat(billing.getInvoice(invoice.id()).dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
    }

    @Test
    void changingTimingPreservesExistingGraceAndLockIn() {
        LeaseRequest req = new LeaseRequest(unitId, tenantId, LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 9),
                new BigDecimal("12600"), BigDecimal.ZERO, null, 5, LateFeeType.NONE, null, BigDecimal.ZERO, BigDecimal.ZERO,
                12, false, null, 11, 30, true, null, true, null, null, null, null, null, null, null, null, null, null);
        LeaseResponse created = leases.create(req, "owner@test");
        LeaseResponse updated = leases.update(created.id(), withTiming(req, RentDueTiming.CYCLE_START));
        assertThat(updated.graceDays()).isEqualTo(5);
        assertThat(updated.lockInMonths()).isEqualTo(11);
    }

    @Test
    void renewedLeaseRetainsAdvancePaymentTiming() {
        LeaseRequest req = withTiming(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 31),
                "12600", true, null, null), RentDueTiming.CYCLE_START);
        LeaseResponse old = leases.create(req, "owner@test");
        LeaseResponse renewed = leases.renew(old.id(), new RenewLeaseRequest(null, LocalDate.of(2027, 12, 31),
                new BigDecimal("12600"), null, null, null, null, true, null));
        assertThat(renewed.rentDueTiming()).isEqualTo("CYCLE_START");
        clock.setDate(LocalDate.of(2027, 1, 1));
        billing.generateForCurrentCycles();
        assertThat(rentFor(renewed.id(), "2027-01").dueDate()).isEqualTo(LocalDate.of(2027, 1, 1));
    }

    @Test
    void noticeWithdrawalPreservesDueDateAndMoveOutShortensPartPaidFinalCycle() {
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 30),
                "12600", true, null, null, null), "owner@test");
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        String originalNotes = "x".repeat(500);
        var storedInvoice = invoiceRepo.findById(invoice.id()).orElseThrow();
        storedInvoice.setNotes(originalNotes);
        invoiceRepo.saveAndFlush(storedInvoice);
        billing.recordPayment(new PaymentRequest(created.id(), invoice.id(), new BigDecimal("5000"),
                PaymentMode.UPI, TODAY, null, null), "owner@test");
        NoticeRequest notice = new NoticeRequest(TODAY, LocalDate.of(2026, 12, 25), null);
        leases.giveNotice(created.id(), notice);
        assertThat(billing.getInvoice(invoice.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        leases.withdrawNotice(created.id());
        assertThat(billing.getInvoice(invoice.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        leases.giveNotice(created.id(), notice);
        leases.close(created.id(), new CloseLeaseRequest(TODAY, "Moved out early"));
        InvoiceResponse closed = billing.getInvoice(invoice.id());
        money(closed.baseAmount(), "12600");
        money(closed.paidAmount(), "5000");
        assertThat(closed.periodEnd()).isEqualTo(TODAY);
        assertThat(closed.dueDate()).isEqualTo(TODAY.plusDays(1));
        assertThat(closed.status()).isEqualTo("PARTIALLY_PAID");
        assertThat(invoiceRepo.findById(invoice.id()).orElseThrow().getNotes()).isEqualTo(originalNotes);
    }

    @Test
    void moveOutDoesNotRewriteLegacyStartDueInvoice() {
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 30),
                "12600", true, null, null, null), "owner@test");
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        var legacy = invoiceRepo.findById(invoice.id()).orElseThrow();
        legacy.setPeriodEnd(LocalDate.of(2026, 12, 31));
        legacy.setDueDate(LocalDate.of(2026, 12, 10));
        invoiceRepo.saveAndFlush(legacy);
        leases.close(created.id(), new CloseLeaseRequest(TODAY, "Moved out"));
        InvoiceResponse unchanged = billing.getInvoice(invoice.id());
        assertThat(unchanged.periodEnd()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(unchanged.dueDate()).isEqualTo(LocalDate.of(2026, 12, 10));
        money(unchanged.baseAmount(), "12600");
    }

    @Test
    void invoiceRaisedDuringNoticeKeepsCycleEndIfNoticeIsWithdrawn() {
        LeaseResponse created = leases.create(lease(LocalDate.of(2026, 12, 10), LocalDate.of(2027, 11, 30),
                "12600", true, null, null, null), "owner@test");
        billing.cancel(rentFor(created.id(), "2026-12").id(), "Recreate cycle");
        leases.giveNotice(created.id(), new NoticeRequest(TODAY, LocalDate.of(2026, 12, 25), null));
        assertThat(billing.generateForCurrentCycles().created()).isEqualTo(1);
        InvoiceResponse invoice = rentFor(created.id(), "2026-12");
        assertThat(invoice.dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
        leases.withdrawNotice(created.id());
        assertThat(billing.getInvoice(invoice.id()).dueDate()).isEqualTo(LocalDate.of(2027, 1, 10));
    }

    @Test
    void shortMonthsKeepCycleBoundariesAndDueDateAfterCycleEnd() {
        LocalDate start = LocalDate.of(2027, 1, 31);
        LocalDate end = LocalDate.of(2028, 12, 31);
        LeaseRequest request = lease(start, end, "31000", true, null, null, null);
        LeaseResponse created = leases.create(request, "owner@test");
        assertThat(created.rentDueDay()).isEqualTo(31);
        assertThat(leases.update(created.id(), request).rentDueDay()).isEqualTo(31);

        clock.setDate(LocalDate.of(2027, 1, 31));
        billing.generateForMonth(YearMonth.of(2027, 1));
        clock.setDate(LocalDate.of(2027, 2, 28));
        billing.generateForMonth(YearMonth.of(2027, 2));
        clock.setDate(LocalDate.of(2028, 2, 29));
        billing.generateForMonth(YearMonth.of(2028, 2));
        assertThat(rentFor(created.id(), "2027-01").dueDate()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(rentFor(created.id(), "2027-02").dueDate()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(rentFor(created.id(), "2028-02").dueDate()).isEqualTo(LocalDate.of(2028, 3, 31));
        assertThat(rentFor(created.id(), "2027-01").periodEnd()).isEqualTo(LocalDate.of(2027, 2, 27));
        assertThat(rentFor(created.id(), "2027-02").periodStart()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(rentFor(created.id(), "2027-02").periodEnd()).isEqualTo(LocalDate.of(2027, 3, 30));
        assertThat(rentFor(created.id(), "2028-02").periodStart()).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void dueDayValidationAllows31ButRejects32() {
        try (var factory = jakarta.validation.Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            LocalDate start = LocalDate.of(2027, 1, 31);
            LocalDate end = LocalDate.of(2028, 12, 31);
            assertThat(validator.validate(lease(start, end, "31000", true, null, null, 31))).isEmpty();
            assertThat(validator.validate(lease(start, end, "31000", true, null, null, 32)))
                    .anySatisfy(v -> assertThat(v.getPropertyPath().toString()).isEqualTo("rentDueDay"));
        }
    }
}
