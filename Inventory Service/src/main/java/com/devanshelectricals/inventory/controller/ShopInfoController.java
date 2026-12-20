package com.devanshelectricals.inventory.controller;

import com.devanshelectricals.common.response.ApiResponse;
import com.devanshelectricals.inventory.entity.ShopSettings;
import com.devanshelectricals.inventory.sales.ShopSettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public, read-only: the few shop details a customer needs to pay by UPI at
 * checkout. Deliberately exposes nothing else from the shop settings.
 */
@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
@Tag(name = "Shop info", description = "Public payee details for UPI payment at checkout")
public class ShopInfoController {

    private static final String DEFAULT_PAYEE = "Devansh Electricals";

    private final ShopSettingsService settings;

    public record ShopPaymentInfo(String payeeName, String upiId) {
    }

    @GetMapping(value = "/shop-info", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "UPI payee details for checkout (null upiId = UPI not set up)")
    public ApiResponse<ShopPaymentInfo> shopInfo() {
        ShopSettings s = settings.current();
        String name = s.getTradeName() != null ? s.getTradeName() : s.getLegalName() != null ? s.getLegalName() : DEFAULT_PAYEE;
        return ApiResponse.success("Shop info", new ShopPaymentInfo(name, s.getUpiId()));
    }
}
