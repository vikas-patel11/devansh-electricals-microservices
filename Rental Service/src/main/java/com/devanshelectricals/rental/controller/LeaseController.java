package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalRequests.*;
import com.devanshelectricals.rental.dto.RentalResponses.*;
import com.devanshelectricals.rental.enums.LeaseStatus;
import com.devanshelectricals.rental.service.BillingService;
import com.devanshelectricals.rental.service.LeaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/rentals/leases")
@RequiredArgsConstructor
@Validated
@Tag(name = "Leases", description = "Agreements: activation, notice, renewal, closing, rent changes and deposits")
@SecurityRequirement(name = "Bearer")
public class LeaseController {

    private final LeaseService service;
    private final BillingService billing;

    @GetMapping("/capabilities")
    public ApiResponse<Map<String, Boolean>> capabilities() {
        return ApiResponse.success("Lease capabilities fetched", Map.of("rentDueTiming", true));
    }

    @GetMapping
    public ApiResponse<PagedResponse<LeaseResponse>> search(@RequestParam(required = false) LeaseStatus status,
                                                            @RequestParam(required = false) Long propertyId,
                                                            @RequestParam(required = false) Long unitId,
                                                            @RequestParam(required = false) Long tenantId,
                                                            @RequestParam(required = false) String search,
                                                            @RequestParam(defaultValue = "0") @Min(0) int page,
                                                            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Leases fetched", service.search(status, propertyId, unitId, tenantId, search, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<LeaseResponse> get(@PathVariable Long id) {
        return ApiResponse.success("Lease fetched", service.get(id));
    }

    @PostMapping
    @Operation(summary = "Create a lease (draft, or active straight away with deposit received and opening dues)")
    public ApiResponse<LeaseResponse> create(@Valid @RequestBody LeaseRequest request) {
        return ApiResponse.success("Lease created", service.create(request, Actor.current()));
    }

    @PutMapping("/{id}")
    public ApiResponse<LeaseResponse> update(@PathVariable Long id, @Valid @RequestBody LeaseRequest request) {
        return ApiResponse.success("Lease updated", service.update(id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a draft lease")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        service.deleteDraft(id);
        return ApiResponse.success("Draft lease deleted");
    }

    @PostMapping("/{id}/activate")
    public ApiResponse<LeaseResponse> activate(@PathVariable Long id) {
        return ApiResponse.success("Lease activated", service.activate(id));
    }

    @PostMapping("/{id}/notice")
    public ApiResponse<LeaseResponse> notice(@PathVariable Long id, @Valid @RequestBody NoticeRequest request) {
        return ApiResponse.success("Notice recorded", service.giveNotice(id, request));
    }

    @PostMapping("/{id}/withdraw-notice")
    public ApiResponse<LeaseResponse> withdrawNotice(@PathVariable Long id) {
        return ApiResponse.success("Notice withdrawn", service.withdrawNotice(id));
    }

    @PostMapping("/{id}/close")
    @Operation(summary = "Tenant moved out: close the lease and free the unit (dues stay collectable)")
    public ApiResponse<LeaseResponse> close(@PathVariable Long id, @Valid @RequestBody CloseLeaseRequest request) {
        return ApiResponse.success("Lease closed", service.close(id, request));
    }

    @PostMapping("/{id}/renew")
    public ApiResponse<LeaseResponse> renew(@PathVariable Long id, @Valid @RequestBody RenewLeaseRequest request) {
        return ApiResponse.success("Lease renewed", service.renew(id, request));
    }

    @GetMapping("/{id}/rent-changes")
    public ApiResponse<List<RentChangeResponse>> rentChanges(@PathVariable Long id) {
        return ApiResponse.success("Rent history fetched", service.rentChanges(id));
    }

    @PostMapping("/{id}/rent-changes")
    @Operation(summary = "Revise the rent from a date (applied on that date by the billing job)")
    public ApiResponse<RentChangeResponse> changeRent(@PathVariable Long id, @Valid @RequestBody RentChangeRequest request) {
        return ApiResponse.success("Rent change saved", service.scheduleRentChange(id, request));
    }

    @PutMapping("/{id}/rent-changes/{changeId}")
    public ApiResponse<RentChangeResponse> updateRentChange(@PathVariable Long id, @PathVariable Long changeId, @Valid @RequestBody RentChangeRequest request) {
        return ApiResponse.success("Rent change updated", service.updateRentChange(id, changeId, request));
    }

    @DeleteMapping("/{id}/rent-changes/{changeId}")
    public ApiResponse<Void> deleteRentChange(@PathVariable Long id, @PathVariable Long changeId) {
        service.deleteRentChange(id, changeId);
        return ApiResponse.success("Rent change deleted");
    }

    @GetMapping("/{id}/deposit")
    public ApiResponse<DepositSummary> deposit(@PathVariable Long id) {
        return ApiResponse.success("Deposit fetched", service.deposit(id));
    }

    @PostMapping("/{id}/deposit")
    @Operation(summary = "Record deposit received, refunded, deducted, forfeited or used for dues")
    public ApiResponse<DepositSummary> addDeposit(@PathVariable Long id, @Valid @RequestBody DepositTxnRequest request) {
        return ApiResponse.success("Deposit updated", service.addDepositTransaction(id, request, Actor.current()));
    }

    @GetMapping("/{id}/statement")
    @Operation(summary = "Ledger of invoices and payments with running balance (includes leases it was renewed from)")
    public ApiResponse<LeaseStatement> statement(@PathVariable Long id) {
        return ApiResponse.success("Statement fetched", billing.statement(id));
    }
}
