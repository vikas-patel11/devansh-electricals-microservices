import type { Metadata } from "next";
import { PageTitle } from "@/components/common/section-heading";
import { CartView } from "@/components/cart/cart-view";

export const metadata: Metadata = { title: "Your cart", robots: { index: false } };

export default function CartPage() {
  return (
    <div className="container-page space-y-8 py-10">
      <PageTitle title="Your cart" description="Prices are checked live against our catalogue." />
      <CartView />
    </div>
  );
}
