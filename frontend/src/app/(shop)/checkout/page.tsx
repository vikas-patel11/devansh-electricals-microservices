import type { Metadata } from "next";
import { PageTitle } from "@/components/common/section-heading";
import { CheckoutView } from "@/components/checkout/checkout-view";

export const metadata: Metadata = { title: "Checkout", robots: { index: false } };

export default function CheckoutPage() {
  return (
    <div className="container-page space-y-8 py-10">
      <PageTitle title="Checkout" description="Confirm your delivery details and place your order." />
      <CheckoutView />
    </div>
  );
}
