"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AddressBlock, OrderItemsTable, OrderProgress, OrderStatusBadge, OrderTotals, PaymentSummary, ShipmentTimeline } from "@/components/account/order-parts";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiClientError } from "@/lib/api/client";
import { adminApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatDate } from "@/lib/utils/format";
import { CUSTOMER_CANCELLABLE, ORDER_IN_FLIGHT } from "@/lib/utils/status";
import { AdminPageHeader, RequireRole } from "./admin-shell";
import { PaymentActions, ShipmentActions } from "./fulfilment-actions";

async function orNull<T>(p: Promise<T>): Promise<T | null> {
  try {
    return await p;
  } catch (e) {
    if (e instanceof ApiClientError && e.status === 404) return null;
    throw e;
  }
}

export function AdminOrderDetail({ orderId }: { orderId: number }) {
  const qc = useQueryClient();
  const [confirmCancel, setConfirmCancel] = useState(false);
  const order = useQuery({
    queryKey: ["admin-order", orderId],
    queryFn: () => adminApi.order(orderId),
    refetchInterval: (q) => (q.state.data && ORDER_IN_FLIGHT.includes(q.state.data.status) ? 4000 : false),
  });
  const payment = useQuery({ queryKey: ["admin-order-payment", orderId], queryFn: () => orNull(adminApi.paymentForOrder(orderId)), enabled: order.isSuccess });
  const shipment = useQuery({ queryKey: ["admin-order-shipment", orderId], queryFn: () => orNull(adminApi.shipmentForOrder(orderId)), enabled: order.isSuccess });

  const cancel = useMutation({
    mutationFn: () => adminApi.cancelOrder(orderId, "Cancelled by store"),
    onSuccess: (o) => {
      qc.setQueryData(["admin-order", orderId], o);
      toast.success("Cancellation requested — stock release follows automatically; any money paid is listed for refund");
    },
    onError: (e) => applyServerErrors(e),
    onSettled: () => setConfirmCancel(false),
  });

  if (order.isLoading) return <Skeleton className="h-[32rem] rounded-xl" />;
  if (order.isError || !order.data) return <ErrorState title="Order not found" action={<Link href="/admin/orders" className="text-sm font-semibold text-navy hover:underline">Back to orders</Link>} />;
  const o = order.data;

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader
        title={`Order ${o.orderNumber}`}
        description={`Placed ${formatDate(o.createdAt, true)}`}
        crumbs={[{ href: "/admin/orders", label: "Orders" }, { href: `/admin/orders/${o.id}`, label: o.orderNumber }]}
        actions={
          <>
            <OrderStatusBadge status={o.status} />
            {CUSTOMER_CANCELLABLE.includes(o.status) && !o.dispatched && (
              <Button variant="outline" size="sm" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setConfirmCancel(true)}>
                Cancel order
              </Button>
            )}
          </>
        }
      />
      <div className="space-y-6">
        <OrderProgress order={o} />
        <div className="grid items-start gap-6 xl:grid-cols-[1fr_22rem]">
          <div className="space-y-6">
            <OrderItemsTable order={o} />
            <div className="grid gap-6 rounded-xl border border-line bg-white p-5 sm:grid-cols-2">
              <AddressBlock title="Delivery address" address={o.shippingAddress} />
              <AddressBlock title="Billing address" address={o.billingAddress} />
            </div>
          </div>
          <aside className="space-y-4">
            {o.paymentReference && (
              <section className="rounded-xl border border-line bg-white p-5">
                <h2 className="text-sm font-bold text-navy">UPI payment (QR)</h2>
                <p className="mt-1 text-xs text-subtle">Transaction ID the customer entered. Match it with your UPI/bank statement.</p>
                <p className="mt-2 font-mono text-base font-semibold text-ink select-all">{o.paymentReference}</p>
              </section>
            )}
            <section className="rounded-xl border border-line bg-surface p-5">
              <h2 className="mb-3 text-sm font-bold text-navy">Totals</h2>
              <OrderTotals order={o} />
            </section>
            <section className="space-y-3 rounded-xl border border-line bg-white p-5">
              <h2 className="text-sm font-bold text-navy">Payment</h2>
              {payment.isLoading ? <Skeleton className="h-16" /> : <PaymentSummary payment={payment.data} />}
              {payment.data && (
                <PaymentActions payment={payment.data} onChanged={(p) => qc.setQueryData(["admin-order-payment", orderId], p)} />
              )}
            </section>
            <section className="space-y-3 rounded-xl border border-line bg-white p-5">
              <h2 className="text-sm font-bold text-navy">Shipment</h2>
              {shipment.isLoading ? <Skeleton className="h-16" /> : <ShipmentTimeline shipment={shipment.data} />}
              {shipment.data && (
                <ShipmentActions
                  shipment={shipment.data}
                  onChanged={(s) => {
                    qc.setQueryData(["admin-order-shipment", orderId], s);
                    qc.invalidateQueries({ queryKey: ["admin-order", orderId] });
                  }}
                />
              )}
            </section>
          </aside>
        </div>
      </div>
      <ConfirmDialog
        open={confirmCancel}
        onOpenChange={setConfirmCancel}
        title={`Cancel order ${o.orderNumber}?`}
        description="Reserved stock is released. If the customer has already paid, send the refund and then choose Mark refunded on the payment. The customer is notified by email."
        confirmLabel="Cancel order"
        destructive
        pending={cancel.isPending}
        onConfirm={() => cancel.mutate()}
      />
    </RequireRole>
  );
}
