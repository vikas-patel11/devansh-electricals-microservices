package com.devanshelectricals.order.entity;

import com.devanshelectricals.common.enums.OrderStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "orders")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String orderNumber;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    @Builder.Default
    private OrderStatus status = OrderStatus.PENDING;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @Builder.Default
    private List<OrderItem> items = new ArrayList<>();

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal gstAmount;

    @Builder.Default
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal shippingCharge = BigDecimal.ZERO;

    @Builder.Default
    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "recipientName", column = @Column(name = "ship_recipient_name", nullable = false)),
            @AttributeOverride(name = "phone", column = @Column(name = "ship_phone", nullable = false)),
            @AttributeOverride(name = "line1", column = @Column(name = "ship_line1", nullable = false)),
            @AttributeOverride(name = "line2", column = @Column(name = "ship_line2")),
            @AttributeOverride(name = "city", column = @Column(name = "ship_city", nullable = false)),
            @AttributeOverride(name = "state", column = @Column(name = "ship_state", nullable = false)),
            @AttributeOverride(name = "pincode", column = @Column(name = "ship_pincode", nullable = false)),
            @AttributeOverride(name = "country", column = @Column(name = "ship_country", nullable = false))
    })
    private AddressSnapshot shippingAddress;

    @Embedded
    @AttributeOverrides({
            @AttributeOverride(name = "recipientName", column = @Column(name = "bill_recipient_name", nullable = false)),
            @AttributeOverride(name = "phone", column = @Column(name = "bill_phone", nullable = false)),
            @AttributeOverride(name = "line1", column = @Column(name = "bill_line1", nullable = false)),
            @AttributeOverride(name = "line2", column = @Column(name = "bill_line2")),
            @AttributeOverride(name = "city", column = @Column(name = "bill_city", nullable = false)),
            @AttributeOverride(name = "state", column = @Column(name = "bill_state", nullable = false)),
            @AttributeOverride(name = "pincode", column = @Column(name = "bill_pincode", nullable = false)),
            @AttributeOverride(name = "country", column = @Column(name = "bill_country", nullable = false))
    })
    private AddressSnapshot billingAddress;

    /** Carried through every saga event this order generates, so its whole lifecycle can be traced across services' logs. */
    @Column(nullable = false, length = 36)
    private String correlationId;

    @Column(length = 255)
    private String cancelReason;

    /** Null on orders placed before checkout offered a choice. */
    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private com.devanshelectricals.common.enums.PaymentMethod paymentMethod;

    /** UPI transaction reference the customer entered after paying by QR (to be matched by the shop). */
    @Column(length = 40)
    private String paymentReference;

    @Column(length = 255)
    private String failureReason;

    /** Set from Shipping Service's ShipmentDispatchedEvent — once the parcel has left, the customer can no longer self-cancel. */
    @Builder.Default
    @Column(nullable = false)
    private boolean dispatched = false;

    @Column(length = 60)
    private String trackingNumber;

    /** Optimistic lock — status transitions are the main thing this protects against concurrent saga-event handling. */
    @Version
    private Long version;

    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public void addItem(OrderItem item) {
        items.add(item);
        item.setOrder(this);
    }
}
