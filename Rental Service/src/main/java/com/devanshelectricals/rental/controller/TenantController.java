package com.devanshelectricals.rental.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.common.response.PagedResponse;
import com.devanshelectricals.rental.dto.RentalRequests.TenantDocumentRequest;
import com.devanshelectricals.rental.dto.RentalRequests.TenantRequest;
import com.devanshelectricals.rental.dto.RentalResponses.TenantDocumentResponse;
import com.devanshelectricals.rental.dto.RentalResponses.TenantResponse;
import com.devanshelectricals.rental.service.TenantService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rentals/tenants")
@RequiredArgsConstructor
@Validated
@Tag(name = "Tenants", description = "Tenant profiles and KYC documents")
@SecurityRequirement(name = "Bearer")
public class TenantController {

    private final TenantService service;

    @GetMapping
    public ApiResponse<PagedResponse<TenantResponse>> search(@RequestParam(required = false) String search,
                                                             @RequestParam(defaultValue = "false") boolean includeInactive,
                                                             @RequestParam(defaultValue = "0") @Min(0) int page,
                                                             @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return ApiResponse.success("Tenants fetched", service.search(search, includeInactive, page, size));
    }

    @GetMapping("/{id}")
    public ApiResponse<TenantResponse> get(@PathVariable Long id) {
        return ApiResponse.success("Tenant fetched", service.get(id));
    }

    @PostMapping
    public ApiResponse<TenantResponse> create(@Valid @RequestBody TenantRequest request) {
        return ApiResponse.success("Tenant added", service.create(request));
    }

    @PutMapping("/{id}")
    public ApiResponse<TenantResponse> update(@PathVariable Long id, @Valid @RequestBody TenantRequest request) {
        return ApiResponse.success("Tenant updated", service.update(id, request));
    }

    @GetMapping("/{id}/documents")
    public ApiResponse<List<TenantDocumentResponse>> documents(@PathVariable Long id) {
        return ApiResponse.success("Documents fetched", service.documents(id));
    }

    @PostMapping("/{id}/documents")
    public ApiResponse<TenantDocumentResponse> addDocument(@PathVariable Long id, @Valid @RequestBody TenantDocumentRequest request) {
        return ApiResponse.success("Document added", service.addDocument(id, request));
    }

    @PutMapping("/{id}/documents/{documentId}")
    public ApiResponse<TenantDocumentResponse> updateDocument(@PathVariable Long id, @PathVariable Long documentId,
                                                              @Valid @RequestBody TenantDocumentRequest request) {
        return ApiResponse.success("Document updated", service.updateDocument(id, documentId, request));
    }

    @DeleteMapping("/{id}/documents/{documentId}")
    public ApiResponse<Void> deleteDocument(@PathVariable Long id, @PathVariable Long documentId) {
        service.deleteDocument(id, documentId);
        return ApiResponse.success("Document removed");
    }
}
