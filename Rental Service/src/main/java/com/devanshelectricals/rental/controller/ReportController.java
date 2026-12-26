package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.rental.dto.ReportResponses.*;
import com.devanshelectricals.rental.scheduler.RentalJobs;
import com.devanshelectricals.rental.service.ReminderService;
import com.devanshelectricals.rental.service.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.Clock;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/rentals")
@RequiredArgsConstructor
@Tag(name = "Rental reports", description = "Owner dashboard, arrears, collections, unit income and deposits")
@SecurityRequirement(name = "Bearer")
public class ReportController {

    private final ReportService reports;
    private final ReminderService reminders;
    private final RentalJobs jobs;
    private final Clock clock;

    @GetMapping("/dashboard")
    public ApiResponse<Dashboard> dashboard() {
        return ApiResponse.success("Dashboard fetched", reports.dashboard());
    }

    @GetMapping("/reports/outstanding")
    @Operation(summary = "Arrears per lease with ageing (0–30, 31–60, 61–90, 90+ days)")
    public ApiResponse<OutstandingReport> outstanding() {
        return ApiResponse.success("Outstanding report fetched", reports.outstanding());
    }

    @GetMapping("/reports/collections")
    public ApiResponse<CollectionReport> collections(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success("Collection report fetched", reports.collections(from, to));
    }

    @GetMapping("/reports/unit-income")
    public ApiResponse<UnitIncomeReport> unitIncome(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ApiResponse.success("Unit income report fetched", reports.unitIncome(from, to));
    }

    @GetMapping("/reports/deposits")
    public ApiResponse<DepositReport> deposits() {
        return ApiResponse.success("Deposit report fetched", reports.depositReport());
    }

    @PostMapping("/jobs/billing")
    @Operation(summary = "Run the daily billing job now (rent changes, current-cycle invoices, overdue + late fees)")
    public ApiResponse<Void> runBilling() {
        jobs.billing();
        return ApiResponse.success("Billing run complete");
    }

    @PostMapping("/jobs/reminders")
    @Operation(summary = "Send today's due/overdue/expiry reminders now (never sends the same reminder twice)")
    public ApiResponse<ReminderRunResult> runReminders() {
        return ApiResponse.success("Reminders processed", reminders.run(LocalDate.now(clock)));
    }
}
