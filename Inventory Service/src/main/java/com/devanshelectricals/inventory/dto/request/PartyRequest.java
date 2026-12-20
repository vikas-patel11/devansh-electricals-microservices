package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/** Create or edit a customer account or a supplier. */
public record PartyRequest(
        @NotBlank(message = "Name is required") @Size(max = 160) String name,
        @Pattern(regexp = "^$|^[0-9+\\- ]{6,20}$", message = "Enter a valid phone number") String phone,
        @Email @Size(max = 120) String email,
        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "Enter a valid 15-character GSTIN") String gstin,
        @Size(max = 300) String address,
        @Pattern(regexp = "^$|^[0-9]{2}$", message = "State code is two digits, e.g. 27") String stateCode,
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal creditLimit,
        /** Only used when creating: money already owed before the account was opened here (either sign). */
        @Digits(integer = 12, fraction = 2) BigDecimal openingBalance,
        @Size(max = 255) String note,
        Boolean active
) {
}
