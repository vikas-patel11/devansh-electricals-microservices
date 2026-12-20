package com.devanshelectricals.order.client;

import java.util.List;

public record CartSnapshot(List<CartLineSnapshot> items) {
}
