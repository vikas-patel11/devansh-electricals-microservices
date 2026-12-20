package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.ChallanRequests;
import com.devanshelectricals.inventory.dto.response.ChallanView;
import com.devanshelectricals.inventory.dto.response.SalesDtos.OfflineSaleView;
import com.devanshelectricals.inventory.sales.BusinessClock;
import com.devanshelectricals.inventory.sales.ChallanService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/inventory/admin/challans")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Delivery challans", description = "Goods sent or received without (or before) a tax invoice")
public class ChallanController {

    private final ChallanService challans;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a delivery challan", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ChallanView> create(@Valid @RequestBody ChallanRequests.Create request, HttpServletRequest http) {
        return ApiResponse.success("Challan created", challans.create(request, userId(http)));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List challans", description = "direction: ALL | OUTWARD | INWARD. status: ALL | OPEN | ISSUED | PARTIALLY_RETURNED | RETURNED | BILLED | CANCELLED.",
            security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<ChallanView>> list(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "ALL") String direction,
            @RequestParam(defaultValue = "ALL") String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        LocalDate t = to != null ? to : BusinessClock.today();
        LocalDate f = from != null ? from : t.minusDays(89);
        return ApiResponse.success("Challans fetched", challans.list(f, t, direction, status, search, page, size));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Challan with its items", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ChallanView> get(@PathVariable Long id) {
        return ApiResponse.success("Challan fetched", challans.get(id));
    }

    @PostMapping(value = "/{id}/returns", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Record goods coming back on a returnable challan", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ChallanView> recordReturn(@PathVariable Long id, @Valid @RequestBody ChallanRequests.Return request) {
        return ApiResponse.success("Return recorded", challans.recordReturn(id, request));
    }

    @PostMapping(value = "/{id}/cancel", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Cancel a challan (ADMIN); its stock effect is undone", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ChallanView> cancel(@PathVariable Long id, @Valid @RequestBody ChallanRequests.Cancel request) {
        return ApiResponse.success("Challan cancelled", challans.cancel(id, request.reason().trim()));
    }

    @PostMapping(value = "/{id}/convert-to-bill", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Bill the goods still with the customer as a counter bill", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<OfflineSaleView> convertToBill(@PathVariable Long id, @Valid @RequestBody ChallanRequests.ConvertToBill request,
                                                      HttpServletRequest http) {
        return ApiResponse.success("Bill created", challans.convertToBill(id, request, userId(http)));
    }

    private static Long userId(HttpServletRequest http) {
        Object id = http.getAttribute("userId");
        return id instanceof Number n ? n.longValue() : null;
    }
}
