package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.inventory.sales.DailyCashService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/inventory/admin/daily-cash")
@RequiredArgsConstructor
public class DailyCashController {
    private final DailyCashService cash;

    @GetMapping("/{date}")
    public ApiResponse<DailyCashService.Summary> summary(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.success("Daily cash fetched", cash.summary(date));
    }

    @PutMapping("/{date}")
    public ApiResponse<DailyCashService.DayView> save(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                      @Valid @RequestBody DailyCashService.DayInput input, HttpServletRequest request) {
        return ApiResponse.success("Cash day saved", cash.saveDay(date, input, userId(request)));
    }

    @PostMapping("/{date}/movements")
    public ApiResponse<DailyCashService.MovementView> add(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                           @Valid @RequestBody DailyCashService.MovementInput input, HttpServletRequest request) {
        return ApiResponse.success("Cash movement recorded", cash.addMovement(date, input, userId(request)));
    }

    @PostMapping("/{date}/movements/{id}/void")
    public ApiResponse<Void> cancel(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date, @PathVariable Long id,
                                    @Valid @RequestBody DailyCashService.VoidInput input, HttpServletRequest request) {
        cash.voidMovement(date, id, input, userId(request));
        return ApiResponse.success("Cash movement voided");
    }

    private Long userId(HttpServletRequest request) {
        Object id = request.getAttribute("userId");
        return id instanceof Number n ? n.longValue() : null;
    }
}
