import type { OrderStatus, PaymentStatus, ShipmentStatus } from "@/types/api";

export type Tone = "success" | "warning" | "danger" | "info" | "neutral";

interface StatusMeta {
  label: string;
  tone: Tone;
  description?: string;
}

export const ORDER_STATUS: Record<OrderStatus, StatusMeta> = {
  PENDING: { label: "Placed", tone: "info", description: "We've received your order." },
  STOCK_RESERVATION_PENDING: { label: "Reserving stock", tone: "info", description: "Reserving your items in our warehouse." },
  STOCK_RESERVED: { label: "Stock reserved", tone: "info", description: "Your items are reserved." },
  STOCK_REJECTED: { label: "Out of stock", tone: "danger", description: "Some items went out of stock. If you've already paid, please contact us for your money back." },
  PAYMENT_PENDING: { label: "Awaiting payment", tone: "warning", description: "Waiting for your payment to be confirmed." },
  PAYMENT_PROCESSING: { label: "Awaiting confirmation", tone: "warning", description: "We'll confirm your order once the payment or cash-on-delivery request has been checked." },
  PAYMENT_FAILED: { label: "Payment failed", tone: "danger", description: "We couldn't confirm your payment. If money left your account, please contact us." },
  CONFIRMED: { label: "Confirmed", tone: "success", description: "Confirmed. We're preparing your shipment." },
  CANCELLATION_PENDING: { label: "Cancelling", tone: "warning", description: "Your cancellation is being processed." },
  CANCELLED: { label: "Cancelled", tone: "neutral", description: "This order was cancelled." },
  COMPLETED: { label: "Delivered", tone: "success", description: "Delivered. Thank you for shopping with us!" },
};

export const PAYMENT_STATUS: Record<PaymentStatus, StatusMeta> = {
  INITIATED: { label: "Initiated", tone: "info" },
  PENDING: { label: "Pending", tone: "warning" },
  SUCCESS: { label: "Paid", tone: "success" },
  FAILED: { label: "Failed", tone: "danger" },
  UNKNOWN: { label: "Being verified", tone: "warning" },
  REFUND_PENDING: { label: "Refund pending", tone: "warning" },
  REFUNDED: { label: "Refunded", tone: "neutral" },
};

export const SHIPMENT_STATUS: Record<ShipmentStatus, StatusMeta> = {
  CREATED: { label: "Preparing", tone: "info" },
  DISPATCHED: { label: "Dispatched", tone: "info" },
  IN_TRANSIT: { label: "In transit", tone: "info" },
  OUT_FOR_DELIVERY: { label: "Out for delivery", tone: "warning" },
  DELIVERED: { label: "Delivered", tone: "success" },
  DELIVERY_FAILED: { label: "Delivery attempt failed", tone: "danger" },
  CANCELLED: { label: "Cancelled", tone: "neutral" },
};

/** Orders a customer may still cancel themselves (mirrors Order Service's state machine; dispatched orders are refused server-side). */
export const CUSTOMER_CANCELLABLE: OrderStatus[] = [
  "PENDING",
  "STOCK_RESERVATION_PENDING",
  "STOCK_RESERVED",
  "PAYMENT_PENDING",
  "PAYMENT_PROCESSING",
  "CONFIRMED",
];

/** Statuses where the saga is still moving on its own — worth polling. */
export const ORDER_IN_FLIGHT: OrderStatus[] = [
  "PENDING",
  "STOCK_RESERVATION_PENDING",
  "STOCK_RESERVED",
  "PAYMENT_PENDING",
  "PAYMENT_PROCESSING",
  "CANCELLATION_PENDING",
];
