package com.devanshelectricals.order.client;

public record AddressSnapshotDto(
        Long id,
        String label,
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
