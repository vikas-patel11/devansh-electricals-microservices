package com.devanshelectricals.shipping.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class ShipmentResponse {
    private Long id;
    private String shipmentNumber;
    private Long orderId;
    private String orderNumber;
    private String status;
    private String courierName;
    private String trackingNumber;
    private int itemCount;
    private BigDecimal orderValue;
    private String recipientName;
    private String phone;
    private String line1;
    private String line2;
    private String city;
    private String state;
    private String pincode;
    private String country;
    private LocalDateTime dispatchedAt;
    private LocalDateTime deliveredAt;
    private LocalDateTime createdAt;
    private List<Tracking> tracking;

    @Data
    @Builder
    public static class Tracking {
        private String status;
        private String location;
        private String note;
        private LocalDateTime at;
    }
}
