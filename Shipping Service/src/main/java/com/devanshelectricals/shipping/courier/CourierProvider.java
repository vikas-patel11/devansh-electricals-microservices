package com.devanshelectricals.shipping.courier;

import com.devanshelectricals.shipping.entity.Shipment;

/**
 * Seam for a real courier/3PL integration (Shiprocket, Delhivery, ...).
 * Only the manual in-house implementation exists in this phase — a real
 * integration would implement this interface and be selected by config,
 * with no change to ShipmentService.
 */
public interface CourierProvider {

    String name();

    /**
     * Books the pickup and returns a tracking number. {@code requestedTrackingNumber}
     * lets an admin record an AWB they already obtained from the courier's own portal.
     */
    String book(Shipment shipment, String requestedTrackingNumber);
}
