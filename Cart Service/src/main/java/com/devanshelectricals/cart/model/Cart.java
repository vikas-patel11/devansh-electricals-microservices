package com.devanshelectricals.cart.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** The Redis value at key {@code cart:{customerId}} — the cart's entire state. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Cart implements Serializable {
    private Long customerId;

    @Builder.Default
    private Map<Long, CartItem> items = new LinkedHashMap<>();

    private Instant updatedAt;
}
