package com.devanshelectricals.order.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
public class OrderSummaryResponse {
    private Long id;
    private String orderNumber;
    private String status;
    private int itemCount;
    private BigDecimal totalAmount;
    private LocalDateTime createdAt;
}
