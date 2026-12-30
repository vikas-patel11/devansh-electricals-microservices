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
        // Rental tenants have no user account, so Rental Service sends their name as a param.
        String name = esc(firstName != null && !firstName.isBlank() ? firstName : p.getOrDefault("tenantName", "there"));
        String order = esc(p.getOrDefault("orderNumber", ""));
        String unit = esc(p.getOrDefault("unitLabel", ""));
        String invoice = esc(p.getOrDefault("invoiceNumber", ""));

        return switch (templateKey) {
            case "ORDER_CONFIRMED" -> message(
                    "Order " + order + " confirmed",
                    "Hello " + name + ",",
                    "Order <strong>" + order + "</strong> is confirmed. "
                            + "Order total: <strong>₹" + esc(p.getOrDefault("totalAmount", "")) + "</strong>. "
                            + "We'll let you know as soon as it ships.",
                    "Devansh Electricals: order " + order + " confirmed. Total Rs." + p.getOrDefault("totalAmount", "") + ".");
            case "ORDER_PAYMENT_FAILED" -> message(
                    "Payment failed for order " + order,
                    "Hello " + name + ",",
                    "We couldn't collect payment for order <strong>" + order + "</strong> ("
                            + esc(p.getOrDefault("reason", "payment declined")) + "). "
                            + "The items have been released. If any money left your account, please contact us. You can place the order again any time.",
                    "Devansh Electricals: payment for order " + order + " could not be confirmed. If you were charged, please contact us.");
            case "ORDER_STOCK_REJECTED" -> message(
                    "Order " + order + " could not be placed",
                    "Hello " + name + ",",
                    "Sorry — one or more items in order <strong>" + order + "</strong> went out of stock before we could reserve them. "
                            + "If you have already paid, please contact us for your money back.",
                    "Devansh Electricals: order " + order + " could not be placed (out of stock). If you paid, please contact us.");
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
            // ── Rental Service (tenants of galas/shops) ──────────────────────────
            case "RENT_INVOICE_ISSUED" -> message(
                    "Rent invoice " + invoice + " for " + unit,
                    "Dear " + name + ",",
                    esc(p.getOrDefault("description", "Rent")) + " for <strong>" + unit + "</strong>: <strong>₹"
                            + esc(p.getOrDefault("amount", "")) + "</strong>, due on <strong>" + esc(p.getOrDefault("dueDate", ""))
                            + "</strong> (invoice " + invoice + "). Balance to pay: ₹" + esc(p.getOrDefault("balance", "")) + ".",
                    "Rent invoice " + p.getOrDefault("invoiceNumber", "") + ": Rs." + p.getOrDefault("balance", "")
                            + " due " + p.getOrDefault("dueDate", "") + " for " + p.getOrDefault("unitLabel", "") + ".");
            case "RENT_DUE_REMINDER" -> message(
                    "Rent due on " + esc(p.getOrDefault("dueDate", "")),
                    "Dear " + name + ",",
                    "A gentle reminder that <strong>₹" + esc(p.getOrDefault("balance", "")) + "</strong> for <strong>" + unit
                            + "</strong> (invoice " + invoice + ") is due on <strong>" + esc(p.getOrDefault("dueDate", "")) + "</strong>.",
                    "Reminder: rent Rs." + p.getOrDefault("balance", "") + " for " + p.getOrDefault("unitLabel", "")
                            + " is due on " + p.getOrDefault("dueDate", "") + ".");
            case "RENT_OVERDUE" -> message(
                    "Rent overdue: ₹" + esc(p.getOrDefault("balance", "")) + " for " + unit,
                    "Dear " + name + ",",
                    "Our records show <strong>₹" + esc(p.getOrDefault("balance", "")) + "</strong> for <strong>" + unit
                            + "</strong> (invoice " + invoice + ", due " + esc(p.getOrDefault("dueDate", "")) + ") is "
                            + esc(p.getOrDefault("daysOverdue", "")) + " day(s) overdue. Please pay at the earliest. "
                            + "If you have already paid, kindly ignore this message.",
                    "Rent of Rs." + p.getOrDefault("balance", "") + " for " + p.getOrDefault("unitLabel", "") + " is overdue since "
                            + p.getOrDefault("dueDate", "") + ". Please pay at the earliest.");
            case "RENT_PAYMENT_RECEIVED" -> message(
                    "Rent received – receipt " + esc(p.getOrDefault("receiptNumber", "")),
                    "Dear " + name + ",",
                    "We received <strong>₹" + esc(p.getOrDefault("amount", "")) + "</strong> (" + esc(p.getOrDefault("mode", ""))
                            + ") on " + esc(p.getOrDefault("receivedOn", "")) + " for <strong>" + unit + "</strong>. Receipt number: <strong>"
                            + esc(p.getOrDefault("receiptNumber", "")) + "</strong>. Balance still due: ₹" + esc(p.getOrDefault("balance", "")) + ". Thank you!",
                    "Received Rs." + p.getOrDefault("amount", "") + " for " + p.getOrDefault("unitLabel", "") + ", receipt "
                            + p.getOrDefault("receiptNumber", "") + ". Balance Rs." + p.getOrDefault("balance", "") + ".");
            case "RENT_LEASE_EXPIRING" -> message(
                    "Your agreement for " + unit + " ends on " + esc(p.getOrDefault("endDate", "")),
                    "Dear " + name + ",",
                    "Your rent agreement for <strong>" + unit + "</strong> ends on <strong>" + esc(p.getOrDefault("endDate", ""))
                            + "</strong> (" + esc(p.getOrDefault("daysLeft", "")) + " days from now). Please get in touch to discuss renewal.",
                    "Your rent agreement for " + p.getOrDefault("unitLabel", "") + " ends on " + p.getOrDefault("endDate", "")
                            + ". Please contact us about renewal.");
            case "RENT_DEPOSIT_REFUNDED" -> message(
                    "Security deposit refunded for " + unit,
                    "Dear " + name + ",",
                    "A security deposit refund of <strong>₹" + esc(p.getOrDefault("amount", "")) + "</strong> for <strong>" + unit
                            + "</strong> was made on " + esc(p.getOrDefault("refundedOn", "")) + ".",
                    "Security deposit refund of Rs." + p.getOrDefault("amount", "") + " for " + p.getOrDefault("unitLabel", "")
                            + " made on " + p.getOrDefault("refundedOn", "") + ".");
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
