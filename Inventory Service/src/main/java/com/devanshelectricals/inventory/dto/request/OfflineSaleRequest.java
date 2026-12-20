package com.devanshelectricals.inventory.dto.request;

import com.devanshelectricals.inventory.enums.PaymentMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** A shop-counter bill (GST tax invoice). */
public record OfflineSaleRequest(
        @Size(max = 120) String customerName,
        @Pattern(regexp = "^$|^[0-9+\\- ]{6,20}$", message = "Enter a valid phone number") String customerPhone,
        @NotNull(message = "Choose how the customer paid") PaymentMode paymentMode,
        /** Optional, for entering an earlier day's bill; defaults to today. Cannot be in the future. */
        @PastOrPresent LocalDate saleDate,
        @Size(max = 255) String note,
        @NotEmpty(message = "Add at least one item") @Size(max = 200) List<@Valid Line> items,
        /** Customer account (udhaar/khata). Required when paymentMode is CREDIT. */
        Long customerId,
        /** Buyer's GSTIN for a B2B invoice; defaults to the customer account's GSTIN. */
        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "Enter a valid 15-character GSTIN") String customerGstin,
        /** Two-digit state code of the place of supply; defaults to the buyer's state, else the shop's. */
        @Pattern(regexp = "^$|^[0-9]{2}$", message = "State code is two digits") String placeOfSupply,
        /** CREDIT bills only: part paid now (cash); the rest goes on the customer's account. */
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amountPaid,
        /** True for a GST tax invoice. False (the default) bills without GST, on its own number series. */
        Boolean withGst
) {
    public record Line(
            @NotNull Long variantId,
            @NotNull @Min(1) @Max(100_000) Integer quantity,
            /** What the shop charges per unit, GST included. */
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal pricePerUnit,
            /** Optional override; defaults to the product's GST rate. */
            @DecimalMin("0.00") @DecimalMax("50.00") BigDecimal gstPercentage
    ) {
    }
}
