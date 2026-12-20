package com.devanshelectricals.shipping.dto;

import com.devanshelectricals.shipping.enums.ShipmentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class StatusUpdateRequest {

    /** IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED or DELIVERY_FAILED. Use the dispatch endpoint for DISPATCHED. */
    @NotNull
    private ShipmentStatus status;

    @Size(max = 120)
    private String location;

    @Size(max = 255)
    private String note;
}
