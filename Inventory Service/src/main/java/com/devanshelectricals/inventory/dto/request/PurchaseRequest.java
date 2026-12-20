package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Goods bought from a supplier. Give either {@code supplierId} (an existing
 * supplier) or {@code supplierName} (found by name, or created).
 */
public record PurchaseRequest(
        @Size(max = 160) String supplierName,
        @Size(max = 80) String supplierInvoiceNumber,
        /** Defaults to today. Cannot be in the future. */
        @PastOrPresent LocalDate purchaseDate,
        @Size(max = 255) String note,
        @NotEmpty(message = "Add at least one item") @Size(max = 500) List<@Valid Line> items,
        Long supplierId,
        /** Paid to the supplier now; the rest is added to what the shop owes them. Defaults to 0 (all on credit). */
        @DecimalMin("0.00") @Digits(integer = 12, fraction = 2) BigDecimal amountPaid,
        /** How {@code amountPaid} was paid; defaults to CASH. */
        com.devanshelectricals.inventory.enums.PaymentMode paymentMode,
        /** True when the supplier charged GST. False (the default) records the purchase without GST. */
        Boolean withGst
) {
    public record Line(
            @NotNull Long variantId,
            @NotNull @Min(1) @Max(1_000_000) Integer quantity,
            /** Price paid per unit, before GST. */
            @NotNull @DecimalMin("0.00") @Digits(integer = 10, fraction = 2) BigDecimal unitCost,
            /** GST the supplier charged on this item; defaults to the item's GST rate. */
            @DecimalMin("0.00") @DecimalMax("50.00") BigDecimal gstPercentage
    ) {
    }
}
