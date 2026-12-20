package com.devanshelectricals.order.client;

/** Only the fields Order Service needs from Cart Service's response — unrecognized JSON fields are ignored by Jackson. */
public record CartLineSnapshot(Long variantId, int quantity) {
}
