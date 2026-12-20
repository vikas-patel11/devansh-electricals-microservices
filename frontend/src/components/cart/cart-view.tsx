"use client";

import { AlertTriangle, ArrowRight, ShoppingCart, Trash2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { QuantitySelector } from "@/components/common/form-controls";
import { EmptyState, ErrorState } from "@/components/common/states";
import { useCartStock } from "@/components/products/stock-status";
import { Button, buttonVariants } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useCart, useClearCart, useRemoveCartItem, useUpdateCartItem } from "@/hooks/use-cart";
import { formatPrice } from "@/lib/utils/format";
import { cn } from "@/lib/utils";

export function CartView() {
  const { data: cart, isLoading, isError, refetch } = useCart();
  const update = useUpdateCartItem();
  const remove = useRemoveCartItem();
  const clear = useClearCart();
  const [confirmClear, setConfirmClear] = useState(false);
  const stock = useCartStock(cart?.items ?? []);

  if (isLoading) {
    return (
      <div className="grid gap-8 lg:grid-cols-[1fr_22rem]">
        <div className="space-y-3">
          {Array.from({ length: 3 }, (_, i) => (
            <Skeleton key={i} className="h-28 rounded-xl" />
          ))}
        </div>
        <Skeleton className="h-64 rounded-xl" />
      </div>
    );
  }
  if (isError || !cart) {
    return <ErrorState description="Your cart couldn't be loaded." action={<Button onClick={() => refetch()}>Try again</Button>} />;
  }
  if (cart.items.length === 0) {
    return (
      <>
        {cart.removedUnavailableItems.length > 0 && <RemovedNotice count={cart.removedUnavailableItems.length} />}
        <EmptyState
          icon={ShoppingCart}
          title="Your cart is empty"
          description="Browse our catalogue and add the products you need."
          action={
            <Link href="/products" className={buttonVariants({ variant: "cta", size: "lg" })}>
              Start shopping
            </Link>
          }
        />
      </>
    );
  }

  const unverified = cart.items.some((i) => !i.priceVerified);
  const busy = update.isPending || remove.isPending || clear.isPending;
  const blocked = stock.problems.length > 0 || !stock.ready;

  return (
    <div className="grid items-start gap-8 lg:grid-cols-[1fr_22rem]">
      <div className="space-y-4">
        {cart.removedUnavailableItems.length > 0 && <RemovedNotice count={cart.removedUnavailableItems.length} />}
        {unverified && (
          <p className="flex items-start gap-2 rounded-lg bg-amber-50 px-4 py-3 text-sm text-amber-900 ring-1 ring-amber-200">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
            We couldn&apos;t confirm current prices for some items right now. Final prices are always re-checked when you place the order.
          </p>
        )}

        {stock.problems.length > 0 && (
          <p role="alert" className="flex items-start gap-2 rounded-lg bg-red-50 px-4 py-3 text-sm text-error ring-1 ring-red-200">
            <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
            Some items aren&apos;t available in the quantity you chose. Remove them or lower the quantity to continue.
          </p>
        )}

        <ul className="divide-y divide-line rounded-xl border border-line bg-white">
          {cart.items.map((item) => {
            const available = stock.byVariant.get(item.variantId);
            const short = available != null && available < item.quantity;
            return (
            <li key={item.variantId} className={cn("flex flex-col gap-4 p-4 sm:flex-row sm:items-center sm:p-5", busy && "opacity-70", short && "bg-red-50/40")}>
              <div className="min-w-0 flex-1">
                <p className="font-semibold text-ink">{item.productName ?? `Item #${item.variantId}`}</p>
                <p className="mt-0.5 text-xs text-subtle">
                  {item.brandName && <>{item.brandName} · </>}SKU <span className="font-mono">{item.sku ?? "—"}</span>
                </p>
                <p className="mt-1.5 text-sm text-subtle">
                  {formatPrice(item.unitPrice)} each
                  {!item.priceVerified && <span className="ml-2 text-xs font-medium text-amber-700">(price not yet re-confirmed)</span>}
                </p>
                {short && (
                  <p className="mt-1 text-xs font-semibold text-error">
                    {available === 0 ? "Out of stock — remove this item to continue" : `Only ${available} in stock — lower the quantity to continue`}
                  </p>
                )}
              </div>
              <div className="flex items-center justify-between gap-4 sm:justify-end">
                <QuantitySelector
                  size="sm"
                  value={item.quantity}
                  disabled={busy}
                  max={available != null && available > 0 ? available : undefined}
                  onChange={(q) => q !== item.quantity && update.mutate({ variantId: item.variantId, quantity: q })}
                />
                <p className="w-24 text-right font-heading font-bold text-ink tabular-nums">{formatPrice(item.lineTotal)}</p>
                <button
                  type="button"
                  onClick={() => remove.mutate(item.variantId)}
                  disabled={busy}
                  className="rounded-md p-2 text-subtle transition hover:bg-red-50 hover:text-error disabled:opacity-40"
                  aria-label={`Remove ${item.productName ?? "item"} from cart`}
                >
                  <Trash2 className="size-4" />
                </button>
              </div>
            </li>
            );
          })}
        </ul>

        <div className="flex flex-wrap items-center justify-between gap-3">
          <Link href="/products" className="text-sm font-semibold text-navy hover:underline">
            ← Continue shopping
          </Link>
          <Button variant="ghost" size="sm" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setConfirmClear(true)} disabled={busy}>
            Clear cart
          </Button>
        </div>
      </div>

      <aside className="rounded-xl border border-line bg-surface p-5 lg:sticky lg:top-40" aria-label="Order summary">
        <h2 className="text-lg font-bold text-navy">Order summary</h2>
        <dl className="mt-4 space-y-2.5 text-sm">
          <div className="flex justify-between">
            <dt className="text-subtle">Items</dt>
            <dd className="font-medium tabular-nums">{cart.itemCount}</dd>
          </div>
          <div className="flex justify-between">
            <dt className="text-subtle">Subtotal (before GST)</dt>
            <dd className="font-semibold tabular-nums">{formatPrice(cart.subtotal)}</dd>
          </div>
        </dl>
        <p className="mt-3 border-t border-line pt-3 text-xs leading-relaxed text-subtle">
          GST is added per item at checkout using each product&apos;s rate, and prices are re-confirmed when you place the order.
        </p>
        {blocked ? (
          <>
            <Button variant="cta" size="xl" className="mt-5 w-full" disabled>
              Proceed to checkout <ArrowRight aria-hidden />
            </Button>
            <p className="mt-2 text-center text-xs text-subtle">
              {stock.problems.length > 0 ? "Fix the items marked in red to continue." : stock.loading ? "Checking stock…" : "Couldn't check stock right now. Please refresh in a moment."}
            </p>
          </>
        ) : (
          <Link href="/checkout" className={cn(buttonVariants({ variant: "cta", size: "xl" }), "mt-5 w-full")}>
            Proceed to checkout <ArrowRight aria-hidden />
          </Link>
        )}
      </aside>

      <ConfirmDialog
        open={confirmClear}
        onOpenChange={setConfirmClear}
        title="Clear your cart?"
        description="All items will be removed from your cart."
        confirmLabel="Clear cart"
        destructive
        pending={clear.isPending}
        onConfirm={() => clear.mutate(undefined, { onSettled: () => setConfirmClear(false) })}
      />
    </div>
  );
}

function RemovedNotice({ count }: { count: number }) {
  return (
    <p className="mb-4 flex items-start gap-2 rounded-lg bg-amber-50 px-4 py-3 text-sm text-amber-900 ring-1 ring-amber-200">
      <AlertTriangle className="mt-0.5 size-4 shrink-0" aria-hidden />
      {count === 1 ? "1 item was" : `${count} items were`} removed from your cart because {count === 1 ? "it is" : "they are"} no longer available.
    </p>
  );
}
