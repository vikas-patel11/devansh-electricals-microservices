package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalRequests.*;
import com.devanshelectricals.rental.dto.RentalResponses.GenerateResult;
import com.devanshelectricals.rental.dto.RentalResponses.InvoiceResponse;
import com.devanshelectricals.rental.dto.RentalResponses.PaymentResponse;
import com.devanshelectricals.rental.enums.InvoiceStatus;
import com.devanshelectricals.rental.service.BillingService;
import com.devanshelectricals.rental.service.ReminderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.YearMonth;

@Slf4j
@RestController
@RequestMapping("/api/rentals")
@RequiredArgsConstructor
@Validated
@Tag(name = "Rent billing", description = "Rent invoices, charges, collections and receipts")
@SecurityRequirement(name = "Bearer")
public class BillingController {

    private final BillingService billing;
    private final ReminderService reminders;

    @GetMapping("/invoices")
    public ApiResponse<PagedResponse<InvoiceResponse>> invoices(@RequestParam(required = false) InvoiceStatus status,
                                                                @RequestParam(defaultValue = "false") boolean openOnly,
                                                                @RequestParam(required = false) Long leaseId,
                                                                @RequestParam(required = false) Long tenantId,
                                                                @RequestParam(required = false) Long propertyId,
                                                                @RequestParam(required = false) String month,
                                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Invoices fetched", billing.searchInvoices(status, openOnly, leaseId, tenantId, propertyId, month, page, size));
    }

    @GetMapping("/invoices/{id}")
    public ApiResponse<InvoiceResponse> invoice(@PathVariable Long id) {
        return ApiResponse.success("Invoice fetched", billing.getInvoice(id));
    }

    @PostMapping("/invoices/generate")
    @Operation(summary = "Raise started rent cycles for a month now (the billing job checks current cycles daily)")
    public ApiResponse<GenerateResult> generate(@Valid @RequestBody GenerateInvoicesRequest request) {
        log.info("Manual rent invoice run for {} by {}", request.month(), Actor.current());
        return ApiResponse.success("Rent invoices raised", billing.generateForMonth(YearMonth.parse(request.month())));
    }

    @PostMapping("/invoices/charges")
    @Operation(summary = "Add a one-off charge (maintenance, electricity, repairs...)")
    public ApiResponse<InvoiceResponse> addCharge(@Valid @RequestBody ChargeRequest request) {
        return ApiResponse.success("Charge added", billing.addCharge(request));
    }

    @PostMapping("/invoices/{id}/waive")
    @Operation(summary = "Forgive part or all of an invoice's balance (e.g. a late fee)")
    public ApiResponse<InvoiceResponse> waive(@PathVariable Long id, @Valid @RequestBody WaiveRequest request) {
        return ApiResponse.success("Amount waived", billing.waive(id, request.amount(), request.reason()));
    }

    @PostMapping("/invoices/{id}/cancel")
    @Operation(summary = "Cancel an invoice raised by mistake (only if nothing has been paid against it)")
    public ApiResponse<InvoiceResponse> cancel(@PathVariable Long id, @Valid @RequestBody ReasonRequest request) {
        return ApiResponse.success("Invoice cancelled", billing.cancel(id, request.reason()));
    }

    @PostMapping("/invoices/{id}/remind")
    @Operation(summary = "Email the tenant a reminder for this invoice now")
    public ApiResponse<Void> remind(@PathVariable Long id) {
        reminders.remindNow(id);
        return ApiResponse.success("Reminder sent");
    }

    @GetMapping("/payments")
    public ApiResponse<PagedResponse<PaymentResponse>> payments(@RequestParam(required = false) Long leaseId,
                                                                @RequestParam(required = false) Long tenantId,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                                @RequestParam(defaultValue = "false") boolean includeVoided,
                                                                @RequestParam(defaultValue = "0") @Min(0) int page,
                                                                @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Payments fetched", billing.searchPayments(leaseId, tenantId, from, to, includeVoided, page, size));
    }

    @GetMapping("/payments/{id}")
    @Operation(summary = "Payment receipt with the invoices it settled")
    public ApiResponse<PaymentResponse> payment(@PathVariable Long id) {
        return ApiResponse.success("Payment fetched", billing.getPayment(id));
    }

    @PostMapping("/payments")
    @Operation(summary = "Record rent received (cash, UPI, bank, cheque, TDS). Settles oldest dues first; extra is kept as advance.")
    public ApiResponse<PaymentResponse> recordPayment(@Valid @RequestBody PaymentRequest request) {
        return ApiResponse.success("Payment recorded", billing.recordPayment(request, Actor.current()));
    }

    @PostMapping("/payments/{id}/void")
    @Operation(summary = "Void a payment entered by mistake or a bounced cheque")
    public ApiResponse<PaymentResponse> voidPayment(@PathVariable Long id, @Valid @RequestBody ReasonRequest request) {
        log.info("Rent payment {} voided by {}: {}", id, Actor.current(), request.reason());
        return ApiResponse.success("Payment voided", billing.voidPayment(id, request.reason()));
    }
}
