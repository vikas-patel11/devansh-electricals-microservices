"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, PartyPopper } from "lucide-react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useSession } from "@/hooks/use-session";
import { ApiClientError } from "@/lib/api/client";
import { orderApi, paymentApi, shipmentApi } from "@/lib/api/endpoints";
import { formatDate } from "@/lib/utils/format";
import { CUSTOMER_CANCELLABLE, ORDER_IN_FLIGHT } from "@/lib/utils/status";
import { AddressBlock, OrderItemsTable, OrderProgress, OrderStatusBadge, OrderTotals, PaymentSummary, ShipmentTimeline } from "./order-parts";
import { RazorpayButton } from "./razorpay-button";

/** A 404 just means "not created yet" for payments/shipments — not an error. */
async function orNull<T>(p: Promise<T>): Promise<T | null> {
  try {
    return await p;
  } catch (e) {
    if (e instanceof ApiClientError && e.status === 404) return null;
    throw e;
  }
}

export function OrderDetail({ orderId }: { orderId: number }) {
  const qc = useQueryClient();
  const { user } = useSession();
  const justPlaced = useSearchParams().get("placed") === "1";
  const [confirmCancel, setConfirmCancel] = useState(false);
  const [awaitingPayment, setAwaitingPayment] = useState(false);

  const order = useQuery({
    queryKey: ["order", orderId],
    queryFn: () => orderApi.get(orderId),
    // The saga runs asynchronously (reservation → payment → confirmation): poll while it's moving.
    // PAYMENT_PROCESSING can wait hours for the shop to check the money, so it is polled slowly.
    refetchInterval: (q) => {
      if (awaitingPayment) return 3000;
      const s = q.state.data?.status;
      return s && ORDER_IN_FLIGHT.includes(s) ? (s === "PAYMENT_PROCESSING" ? 30_000 : 3000) : false;
    },
  });
  const status = order.data?.status;
  const payment = useQuery({
    queryKey: ["order-payment", orderId],
    queryFn: () => orNull(paymentApi.forOrder(orderId)),
    enabled: Boolean(status),
    refetchInterval: status && ORDER_IN_FLIGHT.includes(status) ? (status === "PAYMENT_PROCESSING" ? 30_000 : 3000) : false,
  });
  const shipment = useQuery({
    queryKey: ["order-shipment", orderId],
    queryFn: () => orNull(shipmentApi.forOrder(orderId)),
    enabled: status === "CONFIRMED" || status === "COMPLETED" || status === "CANCELLED",
  });

  const cancel = useMutation({
    mutationFn: () => orderApi.cancel(orderId, "Cancelled by customer"),
    onSuccess: (o) => {
      qc.setQueryData(["order", orderId], o);
      qc.invalidateQueries({ queryKey: ["orders"] });
      toast.success("Cancellation requested");
      setConfirmCancel(false);
    },
    onError: (e) => {
      toast.error(e instanceof ApiClientError ? e.message : "Couldn't cancel this order.");
      setConfirmCancel(false);
    },
  });

  if (order.isLoading) return <Skeleton className="h-[32rem] rounded-xl" />;
  if (order.isError || !order.data) {
    return (
      <ErrorState
        title="Order not found"
        description="We couldn't find this order in your account."
        action={<Link href="/account/orders" className="text-sm font-semibold text-navy hover:underline">Back to orders</Link>}
      />
    );
  }

  const o = order.data;
  const cancellable = CUSTOMER_CANCELLABLE.includes(o.status) && !o.dispatched;

  return (
    <div className="space-y-6">
      <Link href="/account/orders" className="inline-flex items-center gap-1.5 text-sm font-medium text-subtle hover:text-navy">
        <ArrowLeft className="size-4" aria-hidden /> All orders
      </Link>

      {justPlaced && (
        <div className="flex items-start gap-3 rounded-xl bg-green-50 p-4 ring-1 ring-green-200">
          <PartyPopper className="mt-0.5 size-5 shrink-0 text-success" aria-hidden />
          <div className="text-sm">
            <p className="font-bold text-ink">Thank you! Your order {o.orderNumber} has been placed.</p>
            <p className="text-subtle">We&apos;re reserving your items — this page updates automatically.</p>
          </div>
        </div>
      )}

      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <h1 className="text-2xl font-extrabold text-navy">Order {o.orderNumber}</h1>
          <p className="mt-1 text-sm text-subtle">Placed {formatDate(o.createdAt, true)}</p>
        </div>
        <OrderStatusBadge status={o.status} />
      </div>

      <OrderProgress order={o} />

      <div className="grid items-start gap-6 lg:grid-cols-[1fr_20rem]">
        <div className="space-y-6">
          <OrderItemsTable order={o} />
          <div className="grid gap-6 rounded-xl border border-line bg-white p-5 sm:grid-cols-2">
            <AddressBlock title="Delivery address" address={o.shippingAddress} />
            <AddressBlock title="Billing address" address={o.billingAddress} />
          </div>
        </div>

        <aside className="space-y-4">
          <section className="rounded-xl border border-line bg-surface p-5">
            <h2 className="mb-3 text-sm font-bold text-navy">Price breakdown</h2>
            <OrderTotals order={o} />
          </section>
          <section className="rounded-xl border border-line bg-white p-5">
            <h2 className="mb-3 text-sm font-bold text-navy">Payment</h2>
            {payment.isLoading ? <Skeleton className="h-16" /> : <PaymentSummary payment={payment.data} />}
            {payment.data && (
              <div className="mt-4">
                <RazorpayButton payment={payment.data} email={user?.email} onSubmitted={() => setAwaitingPayment(true)} />
              </div>
            )}
          </section>
          <section className="rounded-xl border border-line bg-white p-5">
            <h2 className="mb-3 text-sm font-bold text-navy">Shipment</h2>
            {shipment.isLoading ? <Skeleton className="h-16" /> : <ShipmentTimeline shipment={shipment.data} />}
          </section>
          {cancellable && (
            <Button variant="outline" className="w-full border-red-200 text-error hover:bg-red-50 hover:text-error" onClick={() => setConfirmCancel(true)}>
              Cancel order
            </Button>
          )}
        </aside>
      </div>

      <ConfirmDialog
        open={confirmCancel}
        onOpenChange={setConfirmCancel}
        title="Cancel this order?"
        description={
          o.paymentMethod === "COD"
            ? "Your reserved items will be released. Any cash you've already paid will be refunded by the shop."
            : payment.data?.provider === "MANUAL"
              ? "Your reserved items will be released. If you've already paid, the shop will send your refund."
              : o.status === "CONFIRMED" || o.status === "PAYMENT_PROCESSING"
                ? "Your reserved items will be released and your payment refunded to the original method."
                : "Your reserved items will be released. You haven't been charged for this order."
        }
        confirmLabel="Cancel order"
        destructive
        pending={cancel.isPending}
        onConfirm={() => cancel.mutate()}
      />
    </div>
  );
}
