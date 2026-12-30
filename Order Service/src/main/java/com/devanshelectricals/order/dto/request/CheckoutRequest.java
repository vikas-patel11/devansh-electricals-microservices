package com.devanshelectricals.order.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CheckoutRequest {

    @NotNull(message = "Shipping address is required")
    private Long shippingAddressId;

    /** Defaults to the shipping address when omitted. */
    private Long billingAddressId;

    /**
     * UPI transaction reference (UTR) the customer entered after paying by QR.
     * Stored on the order so the shop can match it against its bank/UPI statement.
     */
    @jakarta.validation.constraints.Pattern(regexp = "^$|^[A-Za-z0-9]{6,35}$", message = "Enter the UPI transaction ID shown in your payment app")
    private String paymentReference;

    /** When omitted: UPI if a transaction reference is sent, otherwise cash on delivery. */
    private com.devanshelectricals.common.enums.PaymentMethod paymentMethod;

    /**
     * The total the customer was shown (and paid by QR). If the server's total
     * differs, checkout is refused so the customer never pays the wrong amount.
     */
    private java.math.BigDecimal expectedTotal;
}
