"use client";

import { CreditCard, Loader2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { Button } from "@/components/ui/button";
import type { Payment } from "@/types/api";

declare global {
  interface Window {
    Razorpay?: new (options: Record<string, unknown>) => { open: () => void };
  }
}

const KEY_ID = process.env.NEXT_PUBLIC_RAZORPAY_KEY_ID;

function loadCheckout(): Promise<boolean> {
  if (window.Razorpay) return Promise.resolve(true);
  return new Promise((resolve) => {
    const s = document.createElement("script");
    s.src = "https://checkout.razorpay.com/v1/checkout.js";
    s.onload = () => resolve(true);
    s.onerror = () => resolve(false);
    document.body.appendChild(s);
  });
}

/**
 * Opens Razorpay Checkout for a payment Payment Service has already created
 * (it holds the Razorpay order id). Completing the popup does NOT mark the
 * order paid — Payment Service only does that from Razorpay's signed
 * webhook; this page keeps polling until the backend confirms.
 * Rendered only when the payment provider is Razorpay and a public key id is configured.
 */
export function RazorpayButton({ payment, email, onSubmitted }: { payment: Payment; email?: string; onSubmitted: () => void }) {
  const [busy, setBusy] = useState(false);
  if (!KEY_ID || payment.provider !== "RAZORPAY" || payment.status !== "PENDING" || !payment.providerOrderId) return null;

  const pay = async () => {
    setBusy(true);
    const ok = await loadCheckout();
    if (!ok || !window.Razorpay) {
      setBusy(false);
      toast.error("Couldn't load the payment window. Check your connection and try again.");
      return;
    }
    const rzp = new window.Razorpay({
      key: KEY_ID,
      order_id: payment.providerOrderId,
      amount: Math.round(payment.amount * 100),
      currency: "INR",
      name: "Devansh Electricals",
      description: `Order ${payment.orderNumber}`,
      prefill: email ? { email } : undefined,
      theme: { color: "#102F59" },
      handler: () => {
        toast.success("Payment submitted. We're confirming it with the bank…");
        onSubmitted();
      },
      modal: { ondismiss: () => setBusy(false) },
    });
    rzp.open();
  };

  return (
    <Button variant="cta" size="xl" className="w-full" onClick={pay} disabled={busy}>
      {busy ? <Loader2 className="animate-spin" aria-hidden /> : <CreditCard aria-hidden />} Pay {payment.amount.toLocaleString("en-IN", { style: "currency", currency: "INR" })}
    </Button>
  );
}
