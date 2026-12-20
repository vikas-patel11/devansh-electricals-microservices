package com.devanshelectricals.kafka.event;

/** Value object: the order's checkout-time shipping address, carried to Shipping Service so it never has to call Order or User Service. */
public record ShippingAddress(
        String recipientName,
        String phone,
        String line1,
        String line2,
        String city,
        String state,
        String pincode,
        String country
) {
}
