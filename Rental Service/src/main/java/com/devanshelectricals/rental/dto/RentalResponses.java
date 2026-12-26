package com.devanshelectricals.rental.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Response bodies for the rental API. Enums are sent as their names. */
public final class RentalResponses {

    private RentalResponses() {
    }

    public record PropertyResponse(
            Long id, String name, String category,
            String addressLine1, String addressLine2, String city, String state, String pincode,
            String notes, boolean active, long unitCount, long occupiedCount
    ) {
    }

    public record LeaseBrief(
            Long id, String leaseNumber, String status, Long tenantId, String tenantName,
            BigDecimal monthlyRent, LocalDate startDate, LocalDate endDate
    ) {
    }

    public record UnitResponse(
            Long id, Long propertyId, String propertyName, String unitNumber, String unitType,
            String floor, BigDecimal areaSqFt, BigDecimal expectedRent, String status,
            String notes, boolean active, LeaseBrief currentLease
    ) {
    }

    public record ElectricityBillResponse(UUID id, String fileName, String contentType, int size) {
    }

    public record ElectricityHistoryItemResponse(
            String accountNumber, String previousName, String newName, LocalDate changedOn, String provider,
            UUID entryId, List<ElectricityBillResponse> bills
    ) {
    }

    public record ElectricityHistoryResponse(Long version, List<ElectricityHistoryItemResponse> entries, boolean billUploads) {
    }

    public record TenantResponse(
            Long id, String name, String contactPerson, String phone, String alternatePhone, String email,
            String pan, String gstin, String address, String notes, boolean active,
            int runningLeases, BigDecimal outstanding, LocalDateTime createdAt
    ) {
    }

    public record TenantDocumentResponse(
            Long id, Long tenantId, String type, String title, String documentNumber, String link,
            LocalDate expiryDate, boolean expired, boolean verified, String notes, LocalDateTime createdAt
    ) {
    }

    public record LeaseResponse(
            Long id, String leaseNumber, String status,
            Long unitId, String unitNumber, String unitType, Long propertyId, String propertyName,
            Long tenantId, String tenantName, String tenantPhone, String tenantEmail,
            LocalDate startDate, LocalDate endDate, BigDecimal monthlyRent, BigDecimal securityDeposit,
            @Schema(description = "Legacy field; use rentDueTiming") int rentDueDay,
            int graceDays, String lateFeeType, BigDecimal lateFeeValue,
            BigDecimal escalationPercent, BigDecimal escalationAmount, int escalationIntervalMonths, LocalDate nextEscalationDate,
            boolean gstApplicable, BigDecimal gstRatePercent, int lockInMonths, int noticePeriodDays,
            LocalDate noticeGivenOn, LocalDate vacateOn, LocalDate closedOn, String closeReason,
            Long renewedFromLeaseId, Long renewedToLeaseId, boolean remindersEnabled, String notes,
            BigDecimal outstanding, BigDecimal overdue, BigDecimal advance, BigDecimal depositHeld,
            Long daysToExpiry, LocalDateTime createdAt, String rentDueTiming
    ) {
    }

    public record RentChangeResponse(
            Long id, LocalDate effectiveFrom, BigDecimal oldRent, BigDecimal newRent, String reason,
            boolean applied, LocalDateTime appliedAt
    ) {
    }

    public record DepositTxnResponse(
            Long id, String type, BigDecimal amount, LocalDate txnDate, String mode, String reference,
            String note, Long paymentId, LocalDateTime createdAt
    ) {
    }

    public record DepositSummary(
            Long leaseId, BigDecimal agreed, BigDecimal held, BigDecimal received, BigDecimal pendingToCollect,
            BigDecimal refunded, BigDecimal deducted, BigDecimal adjustedToRent, List<DepositTxnResponse> transactions
    ) {
    }

    public record AllocationLine(
            Long paymentId, String receiptNumber, Long invoiceId, String invoiceNumber, String description,
            LocalDate receivedOn, String mode, BigDecimal amount
    ) {
    }

    public record InvoiceResponse(
            Long id, String invoiceNumber, String type, String status,
            Long leaseId, String leaseNumber, Long tenantId, String tenantName, Long unitId, String unitNumber,
            String propertyName, String periodMonth, LocalDate periodStart, LocalDate periodEnd, String description,
            LocalDate issueDate, LocalDate dueDate, BigDecimal baseAmount, BigDecimal gstAmount, BigDecimal lateFee,
            BigDecimal waivedAmount, BigDecimal totalAmount, BigDecimal paidAmount, BigDecimal balance,
            long daysOverdue, String notes, List<AllocationLine> payments
    ) {
    }

    public record PaymentResponse(
            Long id, String receiptNumber, Long leaseId, String leaseNumber, Long tenantId, String tenantName,
            String unitNumber, String propertyName, BigDecimal amount, BigDecimal allocatedAmount, BigDecimal advance,
            String mode, LocalDate receivedOn, String reference, String note, boolean voided, String voidReason,
            String recordedBy, LocalDateTime createdAt, List<AllocationLine> allocations
    ) {
    }

    public record StatementEntry(
            LocalDate date, String kind, Long refId, String reference, String description,
            BigDecimal debit, BigDecimal credit, BigDecimal balance
    ) {
    }

    public record LeaseStatement(
            Long leaseId, String leaseNumber, String tenantName, BigDecimal totalBilled, BigDecimal totalPaid,
            BigDecimal closingBalance, List<StatementEntry> entries
    ) {
    }

    public record GenerateResult(String month, int created, int skipped, int failed) {
    }
}
