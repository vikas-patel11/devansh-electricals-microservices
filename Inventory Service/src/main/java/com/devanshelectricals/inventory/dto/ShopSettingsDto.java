package com.devanshelectricals.inventory.dto;

import jakarta.validation.constraints.*;

/** The shop's invoice details, read and written as one object. */
public record ShopSettingsDto(
        @Size(max = 160) String legalName,
        @Size(max = 160) String tradeName,
        @Pattern(regexp = "^$|^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$", message = "Enter a valid 15-character GSTIN") String gstin,
        @Size(max = 200) String addressLine1,
        @Size(max = 200) String addressLine2,
        @Size(max = 80) String city,
        @Size(max = 80) String state,
        @Pattern(regexp = "^$|^[0-9]{2}$", message = "State code is two digits, e.g. 27") String stateCode,
        @Size(max = 10) String pincode,
        @Size(max = 20) String phone,
        @Email @Size(max = 120) String email,
        @Pattern(regexp = "^$|^[A-Z0-9]{1,10}$", message = "Use up to 10 capital letters/digits") String invoicePrefix,
        @Pattern(regexp = "^$|^[A-Z0-9]{1,10}$", message = "Use up to 10 capital letters/digits") String creditNotePrefix,
        @Size(max = 120) String bankName,
        @Size(max = 40) String bankAccountNumber,
        @Size(max = 20) String bankIfsc,
        @Size(max = 60) String upiId,
        @Size(max = 1000) String invoiceTerms,
        /** Read-only: true once the shop's GSTIN and state code are filled in (needed for proper tax invoices). */
        Boolean gstReady,
        @Pattern(regexp = "^$|^[A-Z0-9]{1,10}$", message = "Use up to 10 capital letters/digits") String nonGstPrefix
) {
}
