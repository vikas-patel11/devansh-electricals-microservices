package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.inventory.dto.request.StockAdjustmentRequest;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.ItemDetailsRequest;
import com.devanshelectricals.inventory.dto.request.StockInRequest;
import com.devanshelectricals.inventory.dto.request.ThresholdRequest;
import com.devanshelectricals.inventory.dto.response.InventoryResponse;
import com.devanshelectricals.inventory.dto.response.InventorySummaryResponse;
import com.devanshelectricals.inventory.dto.response.StockMovementResponse;
import com.devanshelectricals.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Inventory", description = "Stock levels, reservations, and admin stock management")
public class InventoryController {

    private final InventoryService service;

    @GetMapping(value = "/{variantId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get stock for a variant", description = "Used by Cart/Order Service to check availability before checkout, and by the storefront to show stock status.")
    public ApiResponse<InventoryResponse> get(@PathVariable Long variantId) {
        return ApiResponse.success("Inventory fetched", service.getByVariantId(variantId));
    }

    @GetMapping(value = "/admin/low-stock", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List variants at or below their low-stock threshold", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<List<InventoryResponse>> lowStock() {
        return ApiResponse.success("Low-stock items fetched", service.listLowStock());
    }

    @GetMapping(value = "/admin/items", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List all tracked variants (paged, filterable)",
            description = "Filter independently by stock status, category, company/brand, product and variant. Search matches SKU, product, brand, category, specification or an exact variant id.",
            security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<InventoryResponse>> list(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String brand,
            @RequestParam(required = false) String product,
            @RequestParam(required = false) Long variantId,
            @RequestParam(defaultValue = "ALL") String filter,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Inventory fetched", service.search(search, category, brand, product, variantId, filter, page, size));
    }

    @GetMapping(value = "/admin/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Inventory headline numbers", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<InventorySummaryResponse> summary() {
        return ApiResponse.success("Inventory summary fetched", service.summary());
    }

    @GetMapping(value = "/admin/movements", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Recent stock movements across all variants", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<StockMovementResponse>> recentMovements(
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Stock movements fetched", service.recentMovements(page, size));
    }

    @GetMapping(value = "/admin/{variantId}/movements", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Stock movement history for one variant", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<StockMovementResponse>> movements(
            @PathVariable Long variantId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Stock movements fetched", service.movements(variantId, page, size));
    }

    @PutMapping(value = "/admin/{variantId}/threshold", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set the low-stock threshold for a variant", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<InventoryResponse> updateThreshold(@PathVariable Long variantId, @Valid @RequestBody ThresholdRequest request) {
        log.info("Admin threshold update: variantId={}, threshold={}", variantId, request.getLowStockThreshold());
        return ApiResponse.success("Low-stock threshold updated", service.updateThreshold(variantId, request.getLowStockThreshold()));
    }

    @PutMapping(value = "/admin/{variantId}/details", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set shop-side details for a variant (HSN code for GST invoices)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<InventoryResponse> updateDetails(@PathVariable Long variantId, @Valid @RequestBody ItemDetailsRequest request) {
        return ApiResponse.success("Item details updated", service.updateDetails(variantId, request.hsnCode()));
    }

    @PostMapping(value = "/admin/stock-in",consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Record goods received", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<InventoryResponse> stockIn(@Valid @RequestBody StockInRequest request) {
        log.info("Admin stock-in: variantId={}, qty={}", request.getVariantId(), request.getQuantity());
        return ApiResponse.success("Stock added", service.stockIn(request));
    }

    @PostMapping(value = "/admin/adjust", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Manually correct stock (damaged/lost goods, stock-take corrections)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<InventoryResponse> adjust(@Valid @RequestBody StockAdjustmentRequest request) {
        log.info("Admin stock adjustment: variantId={}, delta={}", request.getVariantId(), request.getDelta());
        return ApiResponse.success("Stock adjusted", service.adjustStock(request));
    }
}
