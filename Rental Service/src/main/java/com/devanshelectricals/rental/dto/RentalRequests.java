package com.devanshelectricals.rental.dto;

import com.devanshelectricals.rental.enums.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import jakarta.validation.Valid;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Request bodies for the rental API. Validation messages are shown next to the form fields. */
public final class RentalRequests {

    private RentalRequests() {
    }

    private static final String PHONE = "^$|^\\+?[0-9][0-9 -]{6,18}$";
    private static final String PAN = "(?i)^$|^[A-Z]{5}[0-9]{4}[A-Z]$";
    private static final String GSTIN = "(?i)^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$";

    public record PropertyRequest(
            @NotBlank(message = "Property name is required") @Size(max = 150) String name,
            @NotNull(message = "Choose commercial or residential") PropertyCategory category,
            @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @Size(max = 120) String city,
            @Size(max = 80) String state,
            @Pattern(regexp = "^$|^[1-9][0-9]{5}$", message = "Pincode must be 6 digits") String pincode,
            @Size(max = 500) String notes,
            Boolean active
    ) {
    }

    public record UnitRequest(
            @NotNull(message = "Choose a property") Long propertyId,
            @NotBlank(message = "Unit / gala number is required") @Size(max = 60) String unitNumber,
            @NotNull(message = "Choose the unit type") UnitType unitType,
            @Size(max = 60) String floor,
            @PositiveOrZero(message = "Area can't be negative") @Digits(integer = 8, fraction = 2) BigDecimal areaSqFt,
            @PositiveOrZero(message = "Rent can't be negative") @Digits(integer = 10, fraction = 2) BigDecimal expectedRent,
            @Size(max = 500) String notes,
            Boolean active,
            Boolean ownerOccupied
    ) {
    }

    /** OCCUPIED and NOTICE_PERIOD follow the lease. */
    public record UnitStatusRequest(@NotNull UnitStatus status) {
    }

    public record ElectricityBillInput(
            UUID id,
            @Size(max = 160) String fileName,
            @Size(max = 40) String contentType,
            @Size(max = 6990508) String data
    ) {
    }

    public record ElectricityHistoryItem(
            @NotBlank(message = "CA / account number is required") @Size(max = 60) String accountNumber,
            @Size(max = 160) String previousName,
            @Size(max = 160) String newName,
            LocalDate changedOn,
            @Size(max = 120) String provider,
            UUID entryId,
            @Size(max = 20) List<@NotNull @Valid ElectricityBillInput> bills
    ) {
    }

    public record ElectricityHistoryRequest(
            @NotNull Long version,
            @NotNull @Size(max = 100) List<@NotNull @Valid ElectricityHistoryItem> entries,
            Boolean billUploads
    ) {
    }

    public record TenantRequest(
            @NotBlank(message = "Tenant name is required") @Size(max = 160) String name,
            @Size(max = 120) String contactPerson,
            @Pattern(regexp = PHONE, message = "Enter a valid phone number") String phone,
            @Pattern(regexp = PHONE, message = "Enter a valid phone number") String alternatePhone,
            @Email(message = "Enter a valid email") @Size(max = 160) String email,
            @Pattern(regexp = PAN, message = "PAN looks like ABCDE1234F") String pan,
            @Pattern(regexp = GSTIN, message = "GSTIN must be 15 characters, e.g. 27ABCDE1234F1Z5") String gstin,
            @Size(max = 300) String address,
            @Size(max = 500) String notes,
            Boolean active
    ) {
    }

    public record TenantDocumentRequest(
            @NotNull(message = "Choose the document type") DocumentType type,
            @NotBlank(message = "Give the document a title") @Size(max = 150) String title,
            @Size(max = 60) String documentNumber,
            @Pattern(regexp = "^$|^https?://.+", message = "Link must start with http:// or https://") @Size(max = 500) String link,
            LocalDate expiryDate,
            boolean verified,
            @Size(max = 500) String notes
    ) {
    }

    public record LeaseRequest(
            @NotNull(message = "Choose a unit") Long unitId,
            @NotNull(message = "Choose a tenant") Long tenantId,
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate,
            @NotNull(message = "Monthly rent is required") @Positive(message = "Rent must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal monthlyRent,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal securityDeposit,
            @Schema(description = "Legacy field retained for compatibility; use rentDueTiming")
            @Min(value = 1, message = "Due day must be 1–31") @Max(value = 31, message = "Due day must be 1–31") Integer rentDueDay,
            @Min(0) @Max(60) Integer graceDays,
            LateFeeType lateFeeType,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal lateFeeValue,
            @PositiveOrZero @DecimalMax(value = "100", message = "Escalation can't exceed 100%") BigDecimal escalationPercent,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal escalationAmount,
            @Min(1) @Max(60) Integer escalationIntervalMonths,
            Boolean gstApplicable,
            @PositiveOrZero @DecimalMax("28") BigDecimal gstRatePercent,
            @Min(0) @Max(240) Integer lockInMonths,
            @Min(0) @Max(365) Integer noticePeriodDays,
            Boolean remindersEnabled,
            @Size(max = 1000) String notes,
            /* Create-only fields, for bringing an existing tenant onto the system: */
            Boolean activate,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal depositReceived,
            LocalDate depositReceivedOn,
            PaymentMode depositMode,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal openingBalance,
            List<@NotNull @Valid RentStepRequest> rentSchedule,
            @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Month must be yyyy-MM") String paidThrough,
            LocalDate paidOn,
            PaymentMode paidMode,
            List<@NotNull @Valid HistoricalRentPaymentRequest> historicalPayments,
            RentDueTiming rentDueTiming
    ) {
    }

    public record RentStepRequest(
            Long id,
            @NotNull(message = "Effective date is required") LocalDate effectiveFrom,
            @NotNull @Positive @Digits(integer = 10, fraction = 2) BigDecimal newRent,
            @Size(max = 200) String reason
    ) {
    }

    public record HistoricalRentPaymentRequest(
            @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Month must be yyyy-MM") String month,
            @NotNull @Positive(message = "Amount must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull(message = "Payment date is required") LocalDate receivedOn,
            @NotNull(message = "Choose how it was paid") PaymentMode mode
    ) {
    }

    public record NoticeRequest(
            @NotNull(message = "Notice date is required") LocalDate noticeGivenOn,
            @NotNull(message = "Move-out date is required") LocalDate vacateOn,
            @Size(max = 300) String note
    ) {
    }

    public record CloseLeaseRequest(
            @NotNull(message = "Move-out date is required") LocalDate closedOn,
            @Size(max = 300) String reason
    ) {
    }

    public record RenewLeaseRequest(
            /* Defaults to the day after the current lease ends. */
            LocalDate startDate,
            @NotNull(message = "New end date is required") LocalDate endDate,
            @NotNull(message = "New rent is required") @Positive @Digits(integer = 10, fraction = 2) BigDecimal monthlyRent,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal securityDeposit,
            @PositiveOrZero @DecimalMax("100") BigDecimal escalationPercent,
            @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal escalationAmount,
            @Min(1) @Max(60) Integer escalationIntervalMonths,
            /* Move the deposit held on the old lease to the new one (default true). */
            Boolean transferDeposit,
            @Size(max = 1000) String notes
    ) {
    }

    public record RentChangeRequest(
            @NotNull(message = "Effective date is required") LocalDate effectiveFrom,
            @NotNull(message = "New rent is required") @Positive @Digits(integer = 10, fraction = 2) BigDecimal newRent,
            @Size(max = 200) String reason
    ) {
    }

    public record DepositTxnRequest(
            @NotNull(message = "Choose what happened to the deposit") DepositTxnType type,
            @NotNull @Positive(message = "Amount must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            LocalDate txnDate,
            PaymentMode mode,
            @Size(max = 100) String reference,
            @Size(max = 300) String note
    ) {
    }

    public record ChargeRequest(
            @NotNull(message = "Choose a lease") Long leaseId,
            @NotBlank(message = "Describe the charge") @Size(max = 200) String description,
            @NotNull @Positive(message = "Amount must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            boolean applyGst,
            LocalDate dueDate,
            @Size(max = 500) String notes
    ) {
    }

    public record GenerateInvoicesRequest(
            @NotBlank @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "Month must be yyyy-MM") String month
    ) {
    }

    public record WaiveRequest(
            @NotNull @Positive(message = "Amount must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotBlank(message = "Give a reason") @Size(max = 200) String reason
    ) {
    }

    public record ReasonRequest(
            @NotBlank(message = "Give a reason") @Size(max = 300) String reason
    ) {
    }

    public record PaymentRequest(
            @NotNull(message = "Choose a lease") Long leaseId,
            /* Optional: settle this invoice first; the rest goes oldest-first. */
            Long invoiceId,
            @NotNull @Positive(message = "Amount must be more than 0") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull(message = "Choose how it was paid") PaymentMode mode,
            LocalDate receivedOn,
            @Size(max = 100) String reference,
            @Size(max = 300) String note
    ) {
    }
}
