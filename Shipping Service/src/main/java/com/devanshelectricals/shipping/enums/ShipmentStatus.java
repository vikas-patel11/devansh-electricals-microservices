package com.devanshelectricals.shipping.enums;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum ShipmentStatus {
    CREATED,
    DISPATCHED,
    IN_TRANSIT,
    OUT_FOR_DELIVERY,
    DELIVERED,
    DELIVERY_FAILED,
    CANCELLED;

    private static final Map<ShipmentStatus, Set<ShipmentStatus>> NEXT = Map.of(
            CREATED, EnumSet.of(DISPATCHED, CANCELLED),
            DISPATCHED, EnumSet.of(IN_TRANSIT, OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED),
            IN_TRANSIT, EnumSet.of(OUT_FOR_DELIVERY, DELIVERED, DELIVERY_FAILED),
            OUT_FOR_DELIVERY, EnumSet.of(DELIVERED, DELIVERY_FAILED),
            // A failed delivery attempt goes back out (re-attempt) or is finally delivered.
            DELIVERY_FAILED, EnumSet.of(OUT_FOR_DELIVERY, DELIVERED),
            DELIVERED, EnumSet.noneOf(ShipmentStatus.class),
            CANCELLED, EnumSet.noneOf(ShipmentStatus.class)
    );

    public boolean canMoveTo(ShipmentStatus next) {
        return NEXT.get(this).contains(next);
    }
}
