package com.devanshelectricals.shipping.controller;

import com.devanshelectricals.common.exception.UnauthorizedException;
import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.shipping.dto.DispatchRequest;
import com.devanshelectricals.shipping.dto.ShipmentResponse;
import com.devanshelectricals.shipping.dto.StatusUpdateRequest;
import com.devanshelectricals.shipping.service.ShipmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shipments")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Shipments", description = "Shipment tracking and admin fulfilment")
@SecurityRequirement(name = "Bearer")
public class ShipmentController {

    private final ShipmentService shipmentService;

    @GetMapping(value = "/order/{orderId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Track the shipment for one of my orders")
    public ApiResponse<ShipmentResponse> getForOrder(HttpServletRequest request, @PathVariable Long orderId) {
        return ApiResponse.success("Shipment fetched", shipmentService.getForOrder(orderId, userId(request), isAdmin()));
    }

    @GetMapping(value = "/admin", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List shipments (optionally by status, e.g. CREATED = awaiting dispatch)")
    public ApiResponse<PagedResponse<ShipmentResponse>> list(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Shipments fetched", shipmentService.list(status, page, size));
    }

    @PostMapping(value = "/admin/{shipmentId}/dispatch", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Hand the parcel to a courier")
    public ApiResponse<ShipmentResponse> dispatch(@PathVariable Long shipmentId, @Valid @RequestBody DispatchRequest request) {
        log.info("Admin dispatch: shipmentId={}", shipmentId);
        return ApiResponse.success("Shipment dispatched", shipmentService.dispatch(shipmentId, request));
    }

    @PatchMapping(value = "/admin/{shipmentId}/status", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Record a tracking update (in transit, out for delivery, delivered, failed attempt)")
    public ApiResponse<ShipmentResponse> updateStatus(@PathVariable Long shipmentId, @Valid @RequestBody StatusUpdateRequest request) {
        log.info("Admin shipment status update: shipmentId={}, status={}", shipmentId, request.getStatus());
        return ApiResponse.success("Shipment updated", shipmentService.updateStatus(shipmentId, request));
    }

    private Long userId(HttpServletRequest request) {
        Object userId = request.getAttribute("userId");
        if (userId == null) {
            throw new UnauthorizedException("A valid access token is required.");
        }
        return (Long) userId;
    }

    private boolean isAdmin() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
