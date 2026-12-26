package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.rental.dto.RentalRequests.PropertyRequest;
import com.devanshelectricals.rental.dto.RentalRequests.UnitRequest;
import com.devanshelectricals.rental.dto.RentalRequests.UnitStatusRequest;
import com.devanshelectricals.rental.dto.RentalRequests.ElectricityHistoryRequest;
import com.devanshelectricals.rental.dto.RentalResponses.PropertyResponse;
import com.devanshelectricals.rental.dto.RentalResponses.UnitResponse;
import com.devanshelectricals.rental.dto.RentalResponses.ElectricityHistoryResponse;
import com.devanshelectricals.rental.enums.UnitStatus;
import com.devanshelectricals.rental.service.PropertyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/rentals")
@RequiredArgsConstructor
@Tag(name = "Rental properties & units", description = "Buildings and the galas/shops/units in them")
@SecurityRequirement(name = "Bearer")
public class PropertyController {

    private final PropertyService service;

    @GetMapping("/properties")
    @Operation(summary = "List properties with unit and occupancy counts")
    public ApiResponse<List<PropertyResponse>> properties() {
        return ApiResponse.success("Properties fetched", service.listProperties());
    }

    @PostMapping("/properties")
    public ApiResponse<PropertyResponse> createProperty(@Valid @RequestBody PropertyRequest request) {
        return ApiResponse.success("Property added", service.createProperty(request));
    }

    @PutMapping("/properties/{id}")
    public ApiResponse<PropertyResponse> updateProperty(@PathVariable Long id, @Valid @RequestBody PropertyRequest request) {
        return ApiResponse.success("Property updated", service.updateProperty(id, request));
    }

    @GetMapping("/units")
    @Operation(summary = "List units, with the current lease of each occupied unit")
    public ApiResponse<List<UnitResponse>> units(@RequestParam(required = false) Long propertyId,
                                                 @RequestParam(required = false) UnitStatus status,
                                                 @RequestParam(required = false) String search,
                                                 @RequestParam(defaultValue = "false") boolean includeInactive) {
        return ApiResponse.success("Units fetched", service.listUnits(propertyId, status, search, includeInactive));
    }

    @GetMapping("/units/{id}")
    public ApiResponse<UnitResponse> unit(@PathVariable Long id) {
        return ApiResponse.success("Unit fetched", service.getUnit(id));
    }

    @GetMapping("/units/capabilities")
    public ApiResponse<Map<String, Boolean>> unitCapabilities() {
        return ApiResponse.success("Unit capabilities fetched", Map.of("ownerOccupied", true));
    }

    @GetMapping("/units/{id}/electricity-history")
    public ApiResponse<ElectricityHistoryResponse> electricityHistory(@PathVariable Long id) {
        return ApiResponse.success("Electricity history fetched", service.electricityHistory(id));
    }

    @PutMapping("/units/{id}/electricity-history")
    public ApiResponse<ElectricityHistoryResponse> updateElectricityHistory(@PathVariable Long id,
            @Valid @RequestBody ElectricityHistoryRequest request) {
        return ApiResponse.success("Electricity history saved", service.updateElectricityHistory(id, request));
    }

    @GetMapping("/units/{id}/electricity-bills/{billId}")
    public ResponseEntity<byte[]> electricityBill(@PathVariable Long id, @PathVariable UUID billId) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment")
                .header("X-Content-Type-Options", "nosniff")
                .body(service.electricityBill(id, billId));
    }

    @PostMapping("/units")
    public ApiResponse<UnitResponse> createUnit(@Valid @RequestBody UnitRequest request) {
        return ApiResponse.success("Unit added", service.createUnit(request));
    }

    @PutMapping("/units/{id}")
    public ApiResponse<UnitResponse> updateUnit(@PathVariable Long id, @Valid @RequestBody UnitRequest request) {
        return ApiResponse.success("Unit updated", service.updateUnit(id, request));
    }

    @PatchMapping("/units/{id}/status")
    @Operation(summary = "Put a vacant unit under maintenance, or back to vacant")
    public ApiResponse<UnitResponse> setUnitStatus(@PathVariable Long id, @Valid @RequestBody UnitStatusRequest request) {
        return ApiResponse.success("Unit status updated", service.setUnitStatus(id, request.status()));
    }
}
