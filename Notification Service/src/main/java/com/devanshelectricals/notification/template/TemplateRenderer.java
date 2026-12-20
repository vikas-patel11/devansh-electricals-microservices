package com.devanshelectricals.notification.template;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import java.util.Map;

/**
 * Turns a templateKey + params into a subject, an HTML email body and a
 * short SMS text. Every param is HTML-escaped before insertion — params can
 * contain customer-supplied text (e.g. a cancellation reason).
 */
@Component
public class TemplateRenderer {

    public RenderedMessage render(String templateKey, Map<String, String> rawParams, String firstName) {
        Map<String, String> p = rawParams != null ? rawParams : Map.of();
        String name = esc(firstName != null && !firstName.isBlank() ? firstName : "there");
        String order = esc(p.getOrDefault("orderNumber", ""));

        return switch (templateKey) {
            case "ORDER_CONFIRMED" -> message(
                    "Order " + order + " confirmed",
                    "Hello " + name + ",",
                    "Your payment was received and order <strong>" + order + "</strong> is confirmed. "
                            + "Order total: <strong>₹" + esc(p.getOrDefault("totalAmount", "")) + "</strong>. "
                            + "We'll let you know as soon as it ships.",
                    "Devansh Electricals: order " + order + " confirmed. Total Rs." + p.getOrDefault("totalAmount", "") + ".");
            case "ORDER_PAYMENT_FAILED" -> message(
                    "Payment failed for order " + order,
                    "Hello " + name + ",",
                    "We couldn't collect payment for order <strong>" + order + "</strong> ("
                            + esc(p.getOrDefault("reason", "payment declined")) + "). "
                            + "No money was taken and the items have been released. You can place the order again any time.",
                    "Devansh Electricals: payment for order " + order + " failed. No money was taken.");
            case "ORDER_STOCK_REJECTED" -> message(
                    "Order " + order + " could not be placed",
                    "Hello " + name + ",",
                    "Sorry — one or more items in order <strong>" + order + "</strong> went out of stock before we could reserve them. "
                            + "You have not been charged.",
                    "Devansh Electricals: order " + order + " could not be placed (out of stock). You were not charged.");
            case "ORDER_CANCELLED" -> message(
                    "Order " + order + " cancelled",
                    "Hello " + name + ",",
                    "Order <strong>" + order + "</strong> has been cancelled. If you had already paid, your refund is on its way.",
                    "Devansh Electricals: order " + order + " cancelled.");
            case "REFUND_COMPLETED" -> message(
                    "Refund processed for order " + order,
                    "Hello " + name + ",",
                    "A refund of <strong>₹" + esc(p.getOrDefault("amount", "")) + "</strong> for order <strong>" + order
                            + "</strong> has been processed. It may take 5–7 business days to reach your account.",
                    "Devansh Electricals: refund of Rs." + p.getOrDefault("amount", "") + " for order " + order + " processed.");
            case "SHIPMENT_DISPATCHED" -> message(
                    "Order " + order + " has shipped",
                    "Hello " + name + ",",
                    "Order <strong>" + order + "</strong> is on its way with <strong>" + esc(p.getOrDefault("courierName", ""))
                            + "</strong>. Tracking number: <strong>" + esc(p.getOrDefault("trackingNumber", "")) + "</strong>.",
                    "Devansh Electricals: order " + order + " shipped via " + p.getOrDefault("courierName", "")
                            + ", tracking " + p.getOrDefault("trackingNumber", "") + ".");
            case "SHIPMENT_DELIVERED" -> message(
                    "Order " + order + " delivered",
                    "Hello " + name + ",",
                    "Order <strong>" + order + "</strong> has been delivered. Thank you for shopping with Devansh Electricals!",
                    "Devansh Electricals: order " + order + " delivered.");
            case "SHIPMENT_DELIVERY_FAILED" -> message(
                    "Delivery attempt failed for order " + order,
                    "Hello " + name + ",",
                    "We tried to deliver order <strong>" + order + "</strong> but couldn't ("
                            + esc(p.getOrDefault("reason", "")) + "). We'll try again shortly.",
                    "Devansh Electricals: delivery attempt for order " + order + " failed, we will retry.");
            default -> message(
                    "Update from Devansh Electricals",
                    "Hello " + name + ",",
                    "There's an update on your account" + (order.isEmpty() ? "" : " for order <strong>" + order + "</strong>") + ".",
                    "Devansh Electricals: there's an update on your account.");
        };
    }

    private RenderedMessage message(String subject, String greeting, String bodyHtml, String sms) {
        String html = """
                <html>
                  <body style="font-family: Arial, sans-serif; max-width: 600px; margin: auto; color: #333;">
                    <div style="background:#1a73e8;padding:20px;text-align:center;border-radius:8px 8px 0 0;">
                      <h1 style="color:white;margin:0;">⚡ Devansh Electricals</h1>
                    </div>
                    <div style="padding:28px;border:1px solid #e0e0e0;border-top:none;border-radius:0 0 8px 8px;">
                      <p>%s</p>
                      <p>%s</p>
                    </div>
                  </body>
                </html>
                """.formatted(greeting, bodyHtml);
        return new RenderedMessage(subject, html, sms);
    }

    private String esc(String s) {
        return s == null ? "" : HtmlUtils.htmlEscape(s);
    }
}
