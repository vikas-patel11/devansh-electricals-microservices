package com.devanshelectricals.order.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CancelOrderRequest {

    @Size(max = 255)
    private String reason;
}
