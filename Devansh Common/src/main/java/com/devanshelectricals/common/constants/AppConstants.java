package com.devanshelectricals.common.constants;

public final class AppConstants {

    private AppConstants() {
        // utility class — no instances
    }

    public static final String DEFAULT_PAGE_NO   = "0";
    public static final String DEFAULT_PAGE_SIZE = "10";
    public static final String DEFAULT_SORT_BY   = "id";
    public static final String DEFAULT_SORT_DIR  = "asc";

    public static final String TOKEN_PREFIX      = "Bearer ";
    public static final String HEADER_AUTH       = "Authorization";

    // ──────────────────────────────────────────────────────────────── Kafka Topics
    // One topic per event type, deliberately. Each service's Kafka consumer factory
    // binds its JsonDeserializer directly to the one concrete event record expected
    // on that topic (spring.json.add.type.headers=false everywhere) — this avoids
    // needing every consumer to know every producer's event class just to share one
    // mixed-type topic. More topics, far simpler type handling.

    // Product catalog → Inventory (seeds inventory rows), Notification (future)
    public static final String TOPIC_PRODUCT_CATALOG_EVENTS = "product-catalog-events";

    // Order Service — saga orchestration, outbound
    public static final String TOPIC_ORDER_CREATED            = "order-created-events";
    public static final String TOPIC_ORDER_CONFIRMED          = "order-confirmed-events";
    public static final String TOPIC_ORDER_CANCELLED          = "order-cancelled-events";
    public static final String TOPIC_STOCK_RESERVATION_REQUESTED = "stock-reservation-requested-events";
    public static final String TOPIC_STOCK_RELEASE_REQUESTED  = "stock-release-requested-events";

    // Inventory Service — saga participant, outbound (consumed by Order Service)
    public static final String TOPIC_STOCK_RESERVED           = "stock-reserved-events";
    public static final String TOPIC_STOCK_RESERVATION_FAILED = "stock-reservation-failed-events";
    public static final String TOPIC_STOCK_RELEASED           = "stock-released-events";

    // Order Service → Payment Service: start collecting payment for a stock-reserved order
    public static final String TOPIC_PAYMENT_REQUESTED        = "payment-requested-events";

    // Payment Service — saga participant, outbound (consumed by Order Service)
    public static final String TOPIC_PAYMENT_INITIATED        = "payment-initiated-events";
    public static final String TOPIC_PAYMENT_SUCCEEDED        = "payment-succeeded-events";
    public static final String TOPIC_PAYMENT_FAILED           = "payment-failed-events";
    public static final String TOPIC_REFUND_REQUESTED         = "refund-requested-events";
    public static final String TOPIC_REFUND_COMPLETED         = "refund-completed-events";

    // Shipping Service — outbound (consumed by Notification, Order for status display)
    public static final String TOPIC_SHIPMENT_CREATED         = "shipment-created-events";
    public static final String TOPIC_SHIPMENT_DISPATCHED      = "shipment-dispatched-events";
    public static final String TOPIC_SHIPMENT_DELIVERED       = "shipment-delivered-events";

    // Fan-in to Notification Service — every service that owes the customer an
    // email/SMS publishes here instead of calling Notification Service directly,
    // so a notification failure can never fail checkout/payment/order processing.
    public static final String TOPIC_NOTIFICATION_REQUESTED   = "notification-requested-events";

    // ──────────────────────────────────────────────────────────────── Redis Keys
    public static final String REDIS_CART_PREFIX         = "cart:";
    public static final String REDIS_TOKEN_BLACKLIST     = "blacklist:token:";
    public static final String REDIS_REFRESH_PREFIX      = "refresh:";
    public static final String REDIS_OTP_PREFIX          = "otp:reset-password:";
    public static final String REDIS_RATE_LIMIT_PREFIX   = "ratelimit:";
    public static final String REDIS_IDEMPOTENCY_PREFIX  = "idempotency:";
}
