package com.devanshelectricals.shipping.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class DispatchRequest {

    /** Defaults to the configured in-house courier name. */
    @Size(max = 80)
    private String courierName;

    /** The courier's AWB, if already booked on their portal; generated otherwise. */
    @Size(max = 60)
    private String trackingNumber;

    @Size(max = 120)
    private String location;
}
