package com.devanshelectricals.shipping.entity;

import com.devanshelectricals.shipping.enums.ShipmentStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "shipments")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Shipment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String shipmentNumber;

    /** One shipment per order in this phase — enforced here so a redelivered OrderConfirmedEvent can't create a second one. */
    @Column(nullable = false, unique = true)
    private Long orderId;

    @Column(nullable = false, length = 30)
    private String orderNumber;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private ShipmentStatus status = ShipmentStatus.CREATED;

    private String courierName;

    @Column(length = 60)
    private String trackingNumber;

    private int itemCount;

    @Column(precision = 12, scale = 2)
    private BigDecimal orderValue;

    // Shipping-address snapshot, copied from OrderConfirmedEvent.
    private String recipientName;
    private String phone;
    private String line1;
    private String line2;
    private String city;
    private String state;
    private String pincode;
    private String country;

    @Column(nullable = false, length = 36)
    private String correlationId;

    private LocalDateTime dispatchedAt;
    private LocalDateTime deliveredAt;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;
}
