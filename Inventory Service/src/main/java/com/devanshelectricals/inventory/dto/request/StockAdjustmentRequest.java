package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StockAdjustmentRequest {

    @NotNull
    private Long variantId;

    /** Positive to increase available stock, negative to decrease it (e.g. damaged/lost goods). */
    @NotNull
    private Integer delta;

    private String note;
}
