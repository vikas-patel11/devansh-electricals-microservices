package com.devanshelectricals.shipping.courier;

import com.devanshelectricals.shipping.entity.Shipment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * In-house delivery / manually booked courier: no external API call. An
 * admin either supplies the courier's AWB number at dispatch, or a local
 * tracking number is generated.
 */
@Component
public class ManualCourierProvider implements CourierProvider {

    @Value("${shipping.courier.default-name:Devansh Electricals Delivery}")
    private String defaultName;

    @Override
    public String name() {
        return defaultName;
    }

    @Override
    public String book(Shipment shipment, String requestedTrackingNumber) {
        if (requestedTrackingNumber != null && !requestedTrackingNumber.isBlank()) {
            return requestedTrackingNumber.trim();
        }
        return "DE" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
    }
}
