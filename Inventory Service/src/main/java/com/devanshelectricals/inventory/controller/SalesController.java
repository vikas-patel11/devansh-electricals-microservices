package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.inventory.dto.request.OfflineSaleRequest;
import com.devanshelectricals.inventory.dto.request.PurchaseRequest;
import com.devanshelectricals.inventory.dto.request.SaleReturnRequest;
import com.devanshelectricals.inventory.dto.request.VoidSaleRequest;
import com.devanshelectricals.inventory.dto.response.SalesDtos.*;
import com.devanshelectricals.inventory.sales.BusinessClock;
import com.devanshelectricals.inventory.sales.OfflineSaleService;
import com.devanshelectricals.inventory.sales.PurchaseService;
import com.devanshelectricals.inventory.sales.SalesReportService;
import com.devanshelectricals.inventory.sales.SalesReportService.GroupBy;
import com.devanshelectricals.inventory.sales.SalesReportService.SortBy;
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
import java.util.List;

/**
 * Shop sales management: counter billing (offline sales), purchases from
 * suppliers, the combined online + offline sales ledger, and sales reports.
 * Dates are business dates in Indian time, ISO format (yyyy-MM-dd).
 */
@RestController
@RequestMapping("/api/inventory/admin")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Sales & Purchases", description = "Counter billing, supplier purchases, sales ledger and sales reports")
public class SalesController {

    private final OfflineSaleService offlineSales;
    private final PurchaseService purchases;
    private final SalesReportService reports;

    // ───────────────────────────────────────────────────────── counter billing

    @PostMapping(value = "/offline-sales", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a shop-counter bill (deducts stock)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<OfflineSaleView> createOfflineSale(@Valid @RequestBody OfflineSaleRequest request, HttpServletRequest http) {
        log.info("Counter bill: {} line(s), payment={}", request.items().size(), request.paymentMode());
        return ApiResponse.success("Bill created", offlineSales.create(request, userId(http)));
    }

    @GetMapping(value = "/offline-sales", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List counter bills", description = "search: bill number, customer name or phone.", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<OfflineSaleView>> listOfflineSales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        LocalDate t = to != null ? to : BusinessClock.today();
        LocalDate f = from != null ? from : t.minusDays(29);
        return ApiResponse.success("Bills fetched", offlineSales.list(f, t, search, page, size));
    }

    @GetMapping(value = "/offline-sales/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Counter bill with its lines", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<OfflineSaleView> offlineSale(@PathVariable Long id) {
        return ApiResponse.success("Bill fetched", offlineSales.detail(id));
    }

    @PostMapping(value = "/offline-sales/{id}/void", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Cancel a counter bill (ADMIN): stock goes back, sales reversed today", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<OfflineSaleView> voidOfflineSale(@PathVariable Long id, @Valid @RequestBody VoidSaleRequest request, HttpServletRequest http) {
        log.info("Voiding counter bill id={}", id);
        return ApiResponse.success("Bill cancelled", offlineSales.voidSale(id, request.reason().trim(), userId(http)));
    }

    @PostMapping(value = "/offline-sales/{id}/returns", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Return some items from a counter bill (credit note)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<OfflineSaleView> returnItems(@PathVariable Long id, @Valid @RequestBody SaleReturnRequest request, HttpServletRequest http) {
        log.info("Return on bill id={}: {} line(s), refund={}", id, request.items().size(), request.refundMode());
        return ApiResponse.success("Return recorded", offlineSales.createReturn(id, request, userId(http)));
    }

    @GetMapping(value = "/sales", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Sales ledger: every line sold online and offline",
            description = "channel: ALL, ONLINE or OFFLINE. search: SKU, product or brand.", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<SaleLine>> ledger(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "ALL") String channel,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        LocalDate t = to != null ? to : BusinessClock.today();
        LocalDate f = from != null ? from : t.minusDays(29);
        return ApiResponse.success("Sales fetched", offlineSales.ledger(f, t, channel, search, page, size));
    }

    // ───────────────────────────────────────────────────────── purchases

    @PostMapping(value = "/purchases", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Record goods bought from a supplier (adds stock, updates cost)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PurchaseView> createPurchase(@Valid @RequestBody PurchaseRequest request, HttpServletRequest http) {
        log.info("Purchase from {}: {} line(s)", request.supplierName(), request.items().size());
        return ApiResponse.success("Purchase recorded", purchases.create(request, userId(http)));
    }

    @GetMapping(value = "/purchases", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List purchases", description = "search: supplier name or invoice number.", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PagedResponse<PurchaseView>> listPurchases(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        LocalDate t = to != null ? to : BusinessClock.today();
        LocalDate f = from != null ? from : t.minusDays(89);
        return ApiResponse.success("Purchases fetched", purchases.list(f, t, search, supplierId, page, size));
    }

    @GetMapping(value = "/purchases/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Purchase with its lines", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<PurchaseView> purchase(@PathVariable Long id) {
        return ApiResponse.success("Purchase fetched", purchases.detail(id));
    }

    // ───────────────────────────────────────────────────────── reports (ADMIN)

    @GetMapping(value = "/reports/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Online vs offline totals for a date range (default: today)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<SalesSummary> summary(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate t = to != null ? to : BusinessClock.today();
        return ApiResponse.success("Sales summary", reports.summary(from != null ? from : t, t));
    }

    @GetMapping(value = "/reports/daily", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Day-by-day sales and purchases (default: last 30 days)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<List<PeriodRow>> daily(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        LocalDate t = to != null ? to : BusinessClock.today();
        return ApiResponse.success("Daily sales", reports.daily(from != null ? from : t.minusDays(29), t));
    }

    @GetMapping(value = "/reports/monthly", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Month-by-month sales and purchases for a year", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<List<PeriodRow>> monthly(@RequestParam(required = false) Integer year) {
        return ApiResponse.success("Monthly sales", reports.monthly(year != null ? year : BusinessClock.today().getYear()));
    }

    @GetMapping(value = "/reports/ranking", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Top sellers by product, model (variant), brand or category",
            description = "groupBy: PRODUCT, VARIANT, BRAND, CATEGORY. sortBy: UNITS, REVENUE, PROFIT. channel: ALL, ONLINE, OFFLINE.",
            security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<List<RankingRow>> ranking(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "ALL") String channel,
            @RequestParam(defaultValue = "PRODUCT") GroupBy groupBy,
            @RequestParam(defaultValue = "UNITS") SortBy sortBy,
            @RequestParam(defaultValue = "20") @Min(1) @Max(500) int limit) {
        LocalDate t = to != null ? to : BusinessClock.today();
        return ApiResponse.success("Ranking", reports.ranking(from != null ? from : t.minusDays(29), t, channel, groupBy, sortBy, limit));
    }

    @GetMapping(value = "/reports/product-trend", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "One product month by month for a year, with its best month and top models", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<ProductTrend> productTrend(@RequestParam Long productId, @RequestParam(required = false) Integer year) {
        return ApiResponse.success("Product trend", reports.productTrend(productId, year != null ? year : BusinessClock.today().getYear()));
    }

    @GetMapping(value = "/reports/monthly-top", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Top products in each month of a year (seasonality)", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<List<MonthTop>> monthlyTop(@RequestParam(required = false) Integer year,
                                                  @RequestParam(defaultValue = "5") @Min(1) @Max(20) int perMonth) {
        return ApiResponse.success("Monthly top products", reports.monthlyTop(year != null ? year : BusinessClock.today().getYear(), perMonth));
    }

    @GetMapping(value = "/reports/stock-insights", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "What to restock (running out) and what isn't selling", security = @SecurityRequirement(name = "Bearer"))
    public ApiResponse<StockInsights> stockInsights(@RequestParam(defaultValue = "30") int windowDays,
                                                    @RequestParam(defaultValue = "15") int targetCoverDays) {
        return ApiResponse.success("Stock insights", reports.insights(windowDays, targetCoverDays));
    }

    private static Long userId(HttpServletRequest http) {
        Object id = http.getAttribute("userId");
        return id instanceof Number n ? n.longValue() : null;
    }
}
