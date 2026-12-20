package com.devanshelectricals.inventory.dto.response;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
public class StockMovementResponse {
    private Long id;
    private Long variantId;
    private String type;
    private int quantity;
    private Long referenceOrderId;
    private String note;
    private LocalDateTime createdAt;
}
