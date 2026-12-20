package com.devanshelectricals.inventory.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ThresholdRequest {

    /** A variant counts as "low stock" once available quantity falls to this level or below. */
    @NotNull
    @Min(0)
    @Max(1_000_000)
    private Integer lowStockThreshold;
}
