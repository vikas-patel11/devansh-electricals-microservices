"use client";

import { useMutation, useQueries, useQueryClient } from "@tanstack/react-query";
import { Check, CreditCard, Loader2, Lock, MapPin, Plus, ShieldCheck } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useRef, useState, type ReactNode } from "react";
import { toast } from "sonner";
import { AddressFormDialog } from "@/components/account/address-form-dialog";
import { UpiPayDialog } from "@/components/checkout/upi-pay-dialog";
import { useCartStock } from "@/components/products/stock-status";
import { EmptyState, ErrorState } from "@/components/common/states";
import { Button, buttonVariants } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Skeleton } from "@/components/ui/skeleton";
import { useAddresses } from "@/hooks/use-addresses";
import { cartKey, useCart } from "@/hooks/use-cart";
import { useSession } from "@/hooks/use-session";
import { ApiClientError } from "@/lib/api/client";
import { catalogApi, orderApi } from "@/lib/api/endpoints";
import { formatPrice } from "@/lib/utils/format";
import { cn } from "@/lib/utils";
import type { Address, PaymentMethod } from "@/types/api";

function AddressCard({ address, selected, onSelect }: { address: Address; selected: boolean; onSelect: () => void }) {
  return (
    <button
      type="button"
      role="radio"
      aria-checked={selected}
      onClick={onSelect}
      className={cn(
        "relative w-full rounded-lg border p-4 text-left text-sm transition",
        selected ? "border-navy bg-navy/[0.04] ring-1 ring-navy" : "border-line hover:border-navy/40",
      )}
    >
      {selected && (
        <span className="absolute top-3 right-3 flex size-5 items-center justify-center rounded-full bg-navy text-white">
          <Check className="size-3" aria-hidden />
        </span>
      )}
      <p className="pr-8 font-semibold text-ink">
        {address.recipientName}
        {address.label && <span className="ml-2 rounded bg-surface px-1.5 py-0.5 text-[11px] font-medium text-subtle">{address.label}</span>}
      </p>
      <p className="mt-1 text-subtle">
        {address.line1}
        {address.line2 && `, ${address.line2}`}, {address.city}, {address.state} {address.pincode}
      </p>
      <p className="mt-1 text-subtle">{address.phone}</p>
    </button>
  );
}

function Step({ n, title, icon: Icon, children }: { n: number; title: string; icon: typeof MapPin; children: ReactNode }) {
  return (
    <section className="rounded-xl border border-line bg-white p-5 sm:p-6" aria-labelledby={`step-${n}`}>
      <h2 id={`step-${n}`} className="flex items-center gap-3 text-base font-bold text-navy">
        <span className="flex size-7 items-center justify-center rounded-full bg-navy text-xs font-bold text-white">{n}</span>
        <Icon className="size-4 text-subtle" aria-hidden /> {title}
      </h2>
      <div className="mt-5">{children}</div>
    </section>
  );
}

export function CheckoutView() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const { user } = useSession();
  const cart = useCart();
  const addresses = useAddresses();

  const [chosenShippingId, setShippingId] = useState<number | null>(null);
  const [billingSame, setBillingSame] = useState(true);
  const [billingId, setBillingId] = useState<number | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [payOpen, setPayOpen] = useState(false);
  const [method, setMethod] = useState<PaymentMethod>("UPI");
  const stock = useCartStock(cart.data?.items ?? []);
  // One key per checkout visit: a double-click or a retried request returns the
  // same order from Order Service instead of creating a second one. Created on
  // first click (not during render) so it can never be baked into prerendered
  // HTML and shared between visitors.
  const idempotencyKey = useRef<string | null>(null);

  // Derived, not synced in an effect: the customer's pick, else their default address, else the first one.
  const fallbackAddress = addresses.data?.find((a) => a.default) ?? addresses.data?.[0];
  const shippingId = chosenShippingId ?? fallbackAddress?.id ?? null;

  // GST rate per line, for an estimate only — the authoritative tax is computed by Order Service.
  const variantQueries = useQueries({
    queries: (cart.data?.items ?? []).map((i) => ({
      queryKey: ["variant", i.variantId],
      queryFn: () => catalogApi.variant(i.variantId),
      staleTime: 60_000,
    })),
  });
  // Same arithmetic as Order Service (line subtotal and line GST each rounded to paise),
  // so the QR amount equals the order total exactly.
  const round2 = (n: number) => Math.round((n + Number.EPSILON) * 100) / 100;
  const gstEstimate = (cart.data?.items ?? []).reduce((sum, item, idx) => {
    const rate = variantQueries[idx]?.data?.gstPercentage ?? 0;
    return sum + round2((round2(item.lineTotal) * rate) / 100);
  }, 0);
  const payable = round2((cart.data?.items ?? []).reduce((s, i) => s + round2(i.lineTotal), 0) + gstEstimate);
  const gstReady = variantQueries.every((q) => q.isSuccess);

  const placeOrder = useMutation({
    mutationFn: (paymentReference?: string) =>
      orderApi.checkout(
        {
          shippingAddressId: shippingId as number,
          billingAddressId: billingSame ? undefined : (billingId ?? undefined),
          paymentMethod: paymentReference ? "UPI" : "COD",
          paymentReference,
          expectedTotal: paymentReference ? payable : undefined,
        },
        (idempotencyKey.current ??= crypto.randomUUID()),
      ),
    onSuccess: (order) => {
      queryClient.removeQueries({ queryKey: cartKey });
      router.replace(`/account/orders/${order.id}?placed=1`);
    },
    onError: (e) => {
      setPayOpen(false);
      toast.error(e instanceof ApiClientError ? e.message : "We couldn't place your order. Please try again.");
    },
  });

  if (cart.isLoading || addresses.isLoading) {
    return (
      <div className="grid gap-8 lg:grid-cols-[1fr_24rem]">
        <div className="space-y-4">
          <Skeleton className="h-28 rounded-xl" />
          <Skeleton className="h-56 rounded-xl" />
          <Skeleton className="h-28 rounded-xl" />
        </div>
        <Skeleton className="h-80 rounded-xl" />
      </div>
    );
  }
  if (cart.isError || addresses.isError) return <ErrorState description="Checkout couldn't be loaded. Please refresh the page." />;
  if (!cart.data || cart.data.items.length === 0) {
    return (
      <EmptyState
        title="Your cart is empty"
        description="Add products to your cart before checking out."
        action={
          <Link href="/products" className={buttonVariants({ variant: "cta", size: "lg" })}>
            Browse products
          </Link>
        }
      />
    );
  }

  const list = addresses.data ?? [];
  const canPlace = shippingId !== null && (billingSame || billingId !== null) && !placeOrder.isPending;

  return (
    <div className="grid items-start gap-8 lg:grid-cols-[1fr_24rem]">
      <div className="space-y-5">
        <Step n={1} title="Your details" icon={ShieldCheck}>
          <p className="text-sm font-semibold text-ink">
            {user?.firstName} {user?.lastName}
          </p>
          <p className="text-sm text-subtle">{user?.email}</p>
          <p className="mt-2 text-xs text-subtle">
            Order updates are sent to this email. <Link href="/account" className="font-medium text-navy hover:underline">Edit profile</Link>
          </p>
        </Step>

        <Step n={2} title="Delivery address" icon={MapPin}>
          {list.length === 0 ? (
            <div className="rounded-lg border border-dashed border-line p-6 text-center">
              <p className="text-sm text-subtle">You haven&apos;t saved an address yet.</p>
              <Button className="mt-3" onClick={() => setDialogOpen(true)}>
                <Plus aria-hidden /> Add address
              </Button>
            </div>
          ) : (
            <>
              <div role="radiogroup" aria-label="Delivery address" className="grid gap-3 sm:grid-cols-2">
                {list.map((a) => (
                  <AddressCard key={a.id} address={a} selected={a.id === shippingId} onSelect={() => setShippingId(a.id)} />
                ))}
              </div>
              <Button variant="outline" className="mt-4" onClick={() => setDialogOpen(true)}>
                <Plus aria-hidden /> Add a new address
              </Button>

              <label className="mt-6 flex items-center gap-2.5 text-sm font-medium text-ink">
                <Checkbox checked={billingSame} onCheckedChange={(v) => setBillingSame(Boolean(v))} />
                Billing address is the same as delivery
              </label>
              {!billingSame && (
                <div className="mt-4">
                  <p className="mb-3 text-sm font-semibold text-ink">Billing address (shown on your GST invoice)</p>
                  <div role="radiogroup" aria-label="Billing address" className="grid gap-3 sm:grid-cols-2">
                    {list.map((a) => (
                      <AddressCard key={a.id} address={a} selected={a.id === billingId} onSelect={() => setBillingId(a.id)} />
                    ))}
                  </div>
                </div>
              )}
            </>
          )}
        </Step>

        <Step n={3} title="Payment" icon={CreditCard}>
          <fieldset className="grid gap-3 sm:grid-cols-2">
            <legend className="sr-only">Payment method</legend>
            {(
              [
                ["UPI", "UPI", "Scan a QR code, pay, then enter the transaction ID."],
                ["COD", "Cash on delivery", "Pay in cash when your order arrives."],
              ] as const
            ).map(([value, title, hint]) => (
              <label
                key={value}
                className={cn(
                  "flex cursor-pointer gap-3 rounded-lg border p-4 text-sm",
                  method === value ? "border-navy bg-navy/[0.04] ring-1 ring-navy" : "border-line hover:border-navy/40",
                )}
              >
                <input type="radio" name="payment-method" className="mt-0.5 accent-[#102f59]" checked={method === value} onChange={() => setMethod(value)} />
                <span>
                  <span className="block font-semibold text-ink">{title}</span>
                  <span className="text-subtle">{hint}</span>
                </span>
              </label>
            ))}
          </fieldset>
          <p className="mt-3 flex gap-2 text-xs text-subtle">
            <Lock className="size-3.5 shrink-0" aria-hidden /> The shop checks each payment or cash-on-delivery request before confirming the order.
          </p>
        </Step>
      </div>

      <aside className="rounded-xl border border-line bg-surface p-5 lg:sticky lg:top-40" aria-label="Order summary">
        <h2 className="text-lg font-bold text-navy">Order summary</h2>
        <ul className="mt-4 max-h-72 divide-y divide-line overflow-y-auto">
          {cart.data.items.map((i) => (
            <li key={i.variantId} className="flex justify-between gap-3 py-2.5 text-sm">
              <span className="min-w-0">
                <span className="block truncate font-medium text-ink">{i.productName}</span>
                <span className="text-xs text-subtle">
                  {i.quantity} × {formatPrice(i.unitPrice)}
                </span>
              </span>
              <span className="shrink-0 font-semibold tabular-nums">{formatPrice(i.lineTotal)}</span>
            </li>
          ))}
        </ul>
        <dl className="mt-3 space-y-2 border-t border-line pt-3 text-sm">
          <div className="flex justify-between">
            <dt className="text-subtle">Subtotal</dt>
            <dd className="font-medium tabular-nums">{formatPrice(cart.data.subtotal)}</dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-subtle">GST (estimated)</dt>
            <dd className="font-medium tabular-nums">{gstReady ? formatPrice(gstEstimate) : "…"}</dd>
          </div>
          <div className="flex justify-between border-t border-line pt-2 text-base">
            <dt className="font-bold text-ink">Estimated total</dt>
            <dd className="font-heading font-extrabold text-navy tabular-nums">{gstReady ? formatPrice(payable) : "…"}</dd>
          </div>
        </dl>
        <p className="mt-2 text-xs text-subtle">Final prices and tax are confirmed by our system when the order is created.</p>
        {stock.problems.length > 0 && (
          <div role="alert" className="mt-4 rounded-lg bg-red-50 p-3 text-sm text-error ring-1 ring-red-200">
            <p className="font-semibold">Not enough stock for:</p>
            <ul className="mt-1 list-disc pl-5">
              {stock.problems.map((p) => (
                <li key={p.variantId}>{p.name}: {p.available === 0 ? "out of stock" : `only ${p.available} left (you have ${p.wanted})`}</li>
              ))}
            </ul>
            <Link href="/cart" className="mt-2 inline-block font-semibold underline">Update your cart</Link>
          </div>
        )}
        <Button
          variant="cta"
          size="xl"
          className="mt-5 w-full"
          disabled={!canPlace || !gstReady || !stock.ready || stock.problems.length > 0}
          onClick={() => (method === "COD" ? placeOrder.mutate(undefined) : setPayOpen(true))}
        >
          {placeOrder.isPending ? <Loader2 className="animate-spin" aria-hidden /> : <Lock aria-hidden />}
          {placeOrder.isPending ? "Placing order…" : method === "COD" ? "Place order" : gstReady ? `Pay ${formatPrice(payable)}` : "Pay"}
        </Button>
        {shippingId === null && <p className="mt-2 text-center text-xs text-error">Add a delivery address to continue.</p>}
      </aside>

      <UpiPayDialog open={payOpen} onOpenChange={setPayOpen} amount={payable} pending={placeOrder.isPending} onConfirm={(ref) => placeOrder.mutate(ref)} />
      <AddressFormDialog open={dialogOpen} onOpenChange={setDialogOpen} onSaved={(a) => setShippingId(a.id)} />
    </div>
  );
}
