package com.devanshelectricals.cart.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * One line of a cart, as stored in Redis. {@code lastKnown*} fields are a
 * cache of the last successful Product Service lookup — used only as a
 * fallback display when Product Service is unreachable; the authoritative
 * price for any money calculation is always re-fetched, never read from here.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartItem implements Serializable {
    private Long variantId;
    private int quantity;
    private String lastKnownSku;
    private String lastKnownProductName;
    private BigDecimal lastKnownPrice;
    private Instant addedAt;
}
