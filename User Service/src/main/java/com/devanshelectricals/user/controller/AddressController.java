package com.devanshelectricals.user.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.user.dto.request.AddressRequest;
import com.devanshelectricals.user.dto.response.AddressResponse;
import com.devanshelectricals.user.service.AddressService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/users/addresses")
@RequiredArgsConstructor
@Tag(name = "User Addresses", description = "Customer delivery address management")
@SecurityRequirement(name = "Bearer")
public class AddressController {

    private final AddressService addressService;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List my saved addresses")
    public ApiResponse<List<AddressResponse>> list(@AuthenticationPrincipal UserDetails principal) {
        return ApiResponse.success("Addresses fetched", addressService.list(principal.getUsername()));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Get one of my saved addresses")
    public ApiResponse<AddressResponse> get(@AuthenticationPrincipal UserDetails principal, @PathVariable Long id) {
        return ApiResponse.success("Address fetched", addressService.get(principal.getUsername(), id));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a delivery address")
    public ApiResponse<AddressResponse> create(@AuthenticationPrincipal UserDetails principal, @Valid @RequestBody AddressRequest request) {
        log.info("Creating address for: {}", principal.getUsername());
        return ApiResponse.success("Address added", addressService.create(principal.getUsername(), request));
    }

    @PutMapping(value = "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Update a delivery address")
    public ApiResponse<AddressResponse> update(@AuthenticationPrincipal UserDetails principal, @PathVariable Long id, @Valid @RequestBody AddressRequest request) {
        log.info("Updating address: id={}", id);
        return ApiResponse.success("Address updated", addressService.update(principal.getUsername(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a delivery address")
    public void delete(@AuthenticationPrincipal UserDetails principal, @PathVariable Long id) {
        log.info("Deleting address: id={}", id);
        addressService.delete(principal.getUsername(), id);
    }

    @PatchMapping(value = "/{id}/default", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set a saved address as the default")
    public ApiResponse<AddressResponse> setDefault(@AuthenticationPrincipal UserDetails principal, @PathVariable Long id) {
        log.info("Setting default address: id={}", id);
        return ApiResponse.success("Default address updated", addressService.setDefault(principal.getUsername(), id));
    }
}
