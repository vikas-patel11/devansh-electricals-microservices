package com.devanshelectricals.inventory.dto.request;

import com.devanshelectricals.inventory.enums.RefundMode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.util.List;

/** Items coming back from a counter bill. */
public record SaleReturnRequest(
        @NotNull(message = "Choose how the customer gets the money back") RefundMode refundMode,
        @NotBlank(message = "Give a reason") @Size(max = 255) String reason,
        @NotEmpty(message = "Choose at least one item") @Size(max = 200) List<@Valid Line> items
) {
    public record Line(
            /** The bill line (sale entry id) being returned. */
            @NotNull Long saleLineId,
            @NotNull @Min(1) Integer quantity
    ) {
    }
}
