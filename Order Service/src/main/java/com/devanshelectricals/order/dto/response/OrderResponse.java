package com.devanshelectricals.order.dto.response;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class OrderResponse {
    private Long id;
    private String orderNumber;
    private String status;
    private List<OrderItemResponse> items;
    private BigDecimal subtotal;
    private BigDecimal gstAmount;
    private BigDecimal shippingCharge;
    private BigDecimal discountAmount;
    private BigDecimal totalAmount;
    private AddressResponse shippingAddress;
    private AddressResponse billingAddress;
    private String cancelReason;
    private String paymentMethod;
    private String paymentReference;
    private String failureReason;
    private boolean dispatched;
    private String trackingNumber;
    private LocalDateTime createdAt;
}
