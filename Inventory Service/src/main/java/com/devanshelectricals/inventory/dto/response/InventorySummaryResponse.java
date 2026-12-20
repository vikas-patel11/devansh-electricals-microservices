package com.devanshelectricals.inventory.dto.response;

import lombok.Builder;
import lombok.Data;

/** Headline numbers for the admin inventory dashboard. */
@Data
@Builder
public class InventorySummaryResponse {
    /** Variants with an inventory record. */
    private long trackedVariants;
    private long inStock;
    /** Active, above zero but at or below their low-stock threshold. */
    private long lowStock;
    /** Active with nothing available to sell. */
    private long outOfStock;
    private long inactive;
    private long unitsAvailable;
    private long unitsReserved;
}
