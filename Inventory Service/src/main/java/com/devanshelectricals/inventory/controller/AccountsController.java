package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.ShopSettingsDto;
import com.devanshelectricals.inventory.dto.request.PartyRequest;
import com.devanshelectricals.inventory.dto.request.PaymentRequest;
import com.devanshelectricals.inventory.dto.response.SalesDtos.AccountEntryView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.AccountsSummary;
import com.devanshelectricals.inventory.dto.response.SalesDtos.PartyView;
import com.devanshelectricals.inventory.enums.PartyType;
import com.devanshelectricals.inventory.sales.AccountService;
import com.devanshelectricals.inventory.sales.ShopSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

/**
 * Customer accounts (udhaar / khata), suppliers, and the shop's invoice
 * settings. Customers and suppliers share one API shape under
 * /customers and /suppliers.
 */
@RestController
@RequestMapping("/api/inventory/admin")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Accounts", description = "Customer accounts (udhaar), suppliers, and shop invoice settings")
public class AccountsController {

    private final AccountService accounts;
    private final ShopSettingsService settings;

    // ───────────────────────────────────────────────────────── customers

    @GetMapping(value = "/customers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Customer accounts", description = "search: name, phone or GSTIN. dueOnly: only customers who owe money. sort: name | balance.",
            security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<PartyView>> customers(@RequestParam(required = false) String search,
                                                           @RequestParam(defaultValue = "false") boolean dueOnly,
                                                           @RequestParam(defaultValue = "false") boolean includeInactive,
                                                           @RequestParam(defaultValue = "name") String sort,
                                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Customers fetched", accounts.search(PartyType.CUSTOMER, search, dueOnly, includeInactive, sort, page, size));
    }

    @PostMapping(value = "/customers", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Open a customer account", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> createCustomer(@Valid @RequestBody PartyRequest request, HttpServletRequest http) {
        return ApiResponse.success("Customer created", accounts.create(PartyType.CUSTOMER, request, userId(http)));
    }

    @GetMapping(value = "/customers/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Customer account", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> customer(@PathVariable Long id) {
        return ApiResponse.success("Customer fetched", accounts.get(PartyType.CUSTOMER, id));
    }

    @PutMapping(value = "/customers/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Edit a customer account", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> updateCustomer(@PathVariable Long id, @Valid @RequestBody PartyRequest request) {
        return ApiResponse.success("Customer updated", accounts.update(PartyType.CUSTOMER, id, request));
    }

    @DeleteMapping("/customers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a customer account (ADMIN). Must be settled if it has history.", security = @SecurityRequirement(name = "Bearer"))
    public void deleteCustomer(@PathVariable Long id) {
        accounts.delete(PartyType.CUSTOMER, id);
    }

    @GetMapping(value = "/customers/{id}/statement", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Customer account statement, newest first", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<AccountEntryView>> customerStatement(@PathVariable Long id,
                                                                          @RequestParam(defaultValue = "0") @Min(0) int page,
                                                                          @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Statement fetched", accounts.statement(PartyType.CUSTOMER, id, page, size));
    }

    @PostMapping(value = "/customers/{id}/payments", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record money received from a customer", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<AccountEntryView> receivePayment(@PathVariable Long id, @Valid @RequestBody PaymentRequest request, HttpServletRequest http) {
        log.info("Payment received: customerId={}, amount={}, mode={}", id, request.amount(), request.mode());
        return ApiResponse.success("Payment recorded", accounts.recordPayment(PartyType.CUSTOMER, id, request, userId(http)));
    }

    // ───────────────────────────────────────────────────────── suppliers

    @GetMapping(value = "/suppliers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Suppliers", description = "dueOnly: only suppliers the shop owes money to.", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<PartyView>> suppliers(@RequestParam(required = false) String search,
                                                           @RequestParam(defaultValue = "false") boolean dueOnly,
                                                           @RequestParam(defaultValue = "false") boolean includeInactive,
                                                           @RequestParam(defaultValue = "name") String sort,
                                                           @RequestParam(defaultValue = "0") @Min(0) int page,
                                                           @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Suppliers fetched", accounts.search(PartyType.SUPPLIER, search, dueOnly, includeInactive, sort, page, size));
    }

    @PostMapping(value = "/suppliers", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a supplier", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> createSupplier(@Valid @RequestBody PartyRequest request, HttpServletRequest http) {
        return ApiResponse.success("Supplier created", accounts.create(PartyType.SUPPLIER, request, userId(http)));
    }

    @GetMapping(value = "/suppliers/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Supplier", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> supplier(@PathVariable Long id) {
        return ApiResponse.success("Supplier fetched", accounts.get(PartyType.SUPPLIER, id));
    }

    @PutMapping(value = "/suppliers/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Edit a supplier", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PartyView> updateSupplier(@PathVariable Long id, @Valid @RequestBody PartyRequest request) {
        return ApiResponse.success("Supplier updated", accounts.update(PartyType.SUPPLIER, id, request));
    }

    @DeleteMapping("/suppliers/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a supplier (ADMIN). Must be settled if it has history.", security = @SecurityRequirement(name = "Bearer"))
    public void deleteSupplier(@PathVariable Long id) {
        accounts.delete(PartyType.SUPPLIER, id);
    }

    @GetMapping(value = "/suppliers/{id}/statement", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Supplier account statement, newest first", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<AccountEntryView>> supplierStatement(@PathVariable Long id,
                                                                          @RequestParam(defaultValue = "0") @Min(0) int page,
                                                                          @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Statement fetched", accounts.statement(PartyType.SUPPLIER, id, page, size));
    }

    @PostMapping(value = "/suppliers/{id}/payments", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record a payment made to a supplier (ADMIN)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<AccountEntryView> paySupplier(@PathVariable Long id, @Valid @RequestBody PaymentRequest request, HttpServletRequest http) {
        log.info("Payment to supplier: supplierId={}, amount={}, mode={}", id, request.amount(), request.mode());
        return ApiResponse.success("Payment recorded", accounts.recordPayment(PartyType.SUPPLIER, id, request, userId(http)));
    }

    // ───────────────────────────────────────────────────────── summary & settings

    @GetMapping(value = "/accounts/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Money to collect from customers and to pay suppliers", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<AccountsSummary> accountsSummary() {
        return ApiResponse.success("Accounts summary", accounts.summary());
    }

    @GetMapping(value = "/shop-settings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "The shop's invoice details (GSTIN, address, numbering)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ShopSettingsDto> shopSettings() {
        return ApiResponse.success("Shop settings", settings.get());
    }

    @PutMapping(value = "/shop-settings", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update the shop's invoice details (ADMIN)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ShopSettingsDto> updateShopSettings(@Valid @RequestBody ShopSettingsDto request) {
        log.info("Shop settings updated");
        return ApiResponse.success("Shop settings saved", settings.update(request));
    }

    private static Long userId(HttpServletRequest http) {
        Object id = http.getAttribute("userId");
        return id instanceof Number n ? n.longValue() : null;
    }
}
