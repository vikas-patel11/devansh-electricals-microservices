import { Circle, CircleCheck, CircleX, Truck } from "lucide-react";
import { StatusBadge } from "@/components/common/status-badge";
import { formatDate, formatPrice } from "@/lib/utils/format";
import { ORDER_STATUS, PAYMENT_STATUS, SHIPMENT_STATUS } from "@/lib/utils/status";
import { cn } from "@/lib/utils";
import type { Order, OrderAddress, OrderStatus, Payment, Shipment } from "@/types/api";

export function OrderStatusBadge({ status }: { status: OrderStatus }) {
  const meta = ORDER_STATUS[status] ?? { label: status, tone: "neutral" as const };
  return <StatusBadge label={meta.label} tone={meta.tone} />;
}

/** The happy path as customers think about it; failure states are shown as a terminal step. */
const STEPS: { key: string; label: string; reached: OrderStatus[] }[] = [
  { key: "placed", label: "Order placed", reached: ["PENDING", "STOCK_RESERVATION_PENDING", "STOCK_RESERVED", "PAYMENT_PENDING", "PAYMENT_PROCESSING", "CONFIRMED", "COMPLETED"] },
  { key: "reserved", label: "Items reserved", reached: ["STOCK_RESERVED", "PAYMENT_PENDING", "PAYMENT_PROCESSING", "CONFIRMED", "COMPLETED"] },
  { key: "paid", label: "Payment confirmed", reached: ["CONFIRMED", "COMPLETED"] },
  { key: "delivered", label: "Delivered", reached: ["COMPLETED"] },
];

export function OrderProgress({ order }: { order: Order }) {
  const failed = ["STOCK_REJECTED", "PAYMENT_FAILED", "CANCELLED", "CANCELLATION_PENDING"].includes(order.status);
  const meta = ORDER_STATUS[order.status];
  return (
    <div className="rounded-xl border border-line bg-white p-5">
      <ol className="grid gap-4 sm:grid-cols-4">
        {STEPS.map((step) => {
          const done = step.reached.includes(order.status) || (step.key === "placed" && failed);
          const shipped = step.key === "delivered" && order.dispatched && !done;
          const label = step.key === "paid" && order.paymentMethod === "COD" ? "Order confirmed" : step.label;
          return (
            <li key={step.key} className="flex items-center gap-3 sm:flex-col sm:items-start">
              {done ? (
                <CircleCheck className="size-6 text-success" aria-hidden />
              ) : shipped ? (
                <Truck className="size-6 text-navy" aria-hidden />
              ) : (
                <Circle className="size-6 text-line" aria-hidden />
              )}
              <span className={cn("text-sm font-medium", done ? "text-ink" : "text-subtle")}>
                {shipped ? "On its way" : label}
                <span className="sr-only">{done ? " (done)" : " (pending)"}</span>
              </span>
            </li>
          );
        })}
      </ol>
      <div className={cn("mt-5 flex items-start gap-2 rounded-lg px-4 py-3 text-sm", failed ? "bg-red-50 text-red-800" : "bg-surface text-ink")}>
        {failed && <CircleX className="mt-0.5 size-4 shrink-0" aria-hidden />}
        <p>
          <span className="font-semibold">{meta?.label}.</span> {meta?.description}
          {order.failureReason && failed && <span className="block text-xs opacity-80">Reason: {order.failureReason}</span>}
          {order.cancelReason && <span className="block text-xs opacity-80">Cancellation note: {order.cancelReason}</span>}
        </p>
      </div>
    </div>
  );
}

export function OrderItemsTable({ order }: { order: Order }) {
  return (
    <div className="overflow-x-auto rounded-xl border border-line bg-white">
      <table className="w-full min-w-[36rem] text-sm">
        <thead className="bg-surface text-left text-xs tracking-wider text-subtle uppercase">
          <tr>
            <th className="px-4 py-3 font-semibold">Item</th>
            <th className="px-4 py-3 text-right font-semibold">Qty</th>
            <th className="px-4 py-3 text-right font-semibold">Unit price</th>
            <th className="px-4 py-3 text-right font-semibold">GST</th>
            <th className="px-4 py-3 text-right font-semibold">Total</th>
          </tr>
        </thead>
        <tbody className="divide-y divide-line">
          {order.items.map((i) => (
            <tr key={i.variantId}>
              <td className="px-4 py-3">
                <p className="font-medium text-ink">{i.productName}</p>
                <p className="text-xs text-subtle">
                  {i.brandName && `${i.brandName} · `}SKU <span className="font-mono">{i.sku}</span>
                </p>
              </td>
              <td className="px-4 py-3 text-right tabular-nums">{i.quantity}</td>
              <td className="px-4 py-3 text-right tabular-nums">{formatPrice(i.unitPrice)}</td>
              <td className="px-4 py-3 text-right text-subtle tabular-nums">
                {formatPrice(i.lineGstAmount)}
                <span className="block text-[11px]">@ {i.gstPercentage}%</span>
              </td>
              <td className="px-4 py-3 text-right font-semibold tabular-nums">{formatPrice(i.lineTotal)}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

export function OrderTotals({ order }: { order: Order }) {
  const rows: [string, number][] = [
    ["Subtotal", order.subtotal],
    ["GST", order.gstAmount],
    ["Shipping", order.shippingCharge],
  ];
  return (
    <dl className="space-y-2 text-sm">
      {rows.map(([label, value]) => (
        <div key={label} className="flex justify-between">
          <dt className="text-subtle">{label}</dt>
          <dd className="tabular-nums">{label === "Shipping" && value === 0 ? "Free" : formatPrice(value)}</dd>
        </div>
      ))}
      {order.discountAmount > 0 && (
        <div className="flex justify-between text-success">
          <dt>Discount</dt>
          <dd className="tabular-nums">−{formatPrice(order.discountAmount)}</dd>
        </div>
      )}
      <div className="flex justify-between border-t border-line pt-2 text-base">
        <dt className="font-bold text-ink">Total</dt>
        <dd className="font-heading font-extrabold text-navy tabular-nums">{formatPrice(order.totalAmount)}</dd>
      </div>
    </dl>
  );
}

export function AddressBlock({ title, address }: { title: string; address: OrderAddress | null }) {
  if (!address) return null;
  return (
    <div>
      <h3 className="text-xs font-bold tracking-wider text-subtle uppercase">{title}</h3>
      <p className="mt-2 text-sm leading-relaxed text-ink">
        <span className="font-semibold">{address.recipientName}</span>
        <br />
        {address.line1}
        {address.line2 && `, ${address.line2}`}
        <br />
        {address.city}, {address.state} {address.pincode}
        <br />
        {address.phone}
      </p>
    </div>
  );
}

export function PaymentSummary({ payment }: { payment: Payment | null | undefined }) {
  if (!payment) return <p className="text-sm text-subtle">Payment hasn&apos;t started yet — it begins once your items are reserved.</p>;
  const cash = payment.paymentMethod === "COD";
  const meta =
    payment.status === "PENDING" && payment.provider === "MANUAL"
      ? { label: cash ? "Pay on delivery" : "Being verified", tone: PAYMENT_STATUS.PENDING.tone }
      : PAYMENT_STATUS[payment.status];
  const method = cash ? "Cash on delivery" : { MOCK: "Test payment (development)", RAZORPAY: "Razorpay", MANUAL: "UPI" }[payment.provider];
  return (
    <div className="space-y-2 text-sm">
      <div className="flex items-center justify-between">
        <span className="text-subtle">Status</span>
        <StatusBadge label={meta.label} tone={meta.tone} />
      </div>
      <div className="flex justify-between">
        <span className="text-subtle">Amount</span>
        <span className="font-semibold tabular-nums">{formatPrice(payment.amount)}</span>
      </div>
      <div className="flex justify-between">
        <span className="text-subtle">Method</span>
        <span>{method}</span>
      </div>
      {payment.providerPaymentId && (
        <div className="flex justify-between gap-3">
          <span className="text-subtle">Reference</span>
          <span className="truncate font-mono text-xs">{payment.providerPaymentId}</span>
        </div>
      )}
      {payment.failureReason && payment.status !== "SUCCESS" && <p className="text-xs text-error">{payment.failureReason}</p>}
      {payment.refunds.length > 0 && (
        <div className="border-t border-line pt-2">
          <p className="text-xs font-semibold text-subtle uppercase">Refunds</p>
          {payment.refunds.map((r) => (
            <p key={r.id} className="mt-1 flex justify-between text-xs">
              <span>
                {formatDate(r.createdAt)} · {r.status}
              </span>
              <span className="tabular-nums">{formatPrice(r.amount)}</span>
            </p>
          ))}
        </div>
      )}
    </div>
  );
}

export function ShipmentTimeline({ shipment }: { shipment: Shipment | null | undefined }) {
  if (!shipment) return <p className="text-sm text-subtle">Your shipment is created as soon as the order is confirmed.</p>;
  const meta = SHIPMENT_STATUS[shipment.status];
  return (
    <div className="space-y-4 text-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <span className="font-mono text-xs text-subtle">{shipment.shipmentNumber}</span>
        <StatusBadge label={meta.label} tone={meta.tone} />
      </div>
      {shipment.trackingNumber && (
        <p>
          <span className="text-subtle">Courier:</span> <span className="font-medium">{shipment.courierName}</span>
          <br />
          <span className="text-subtle">Tracking no.:</span> <span className="font-mono font-semibold">{shipment.trackingNumber}</span>
        </p>
      )}
      <ol className="relative space-y-4 border-l border-line pl-5">
        {[...shipment.tracking].reverse().map((t, i) => (
          <li key={`${t.at}-${i}`} className="relative">
            <span className={cn("absolute top-1 -left-[1.6rem] size-2.5 rounded-full ring-4 ring-white", i === 0 ? "bg-orange" : "bg-line")} aria-hidden />
            <p className="font-semibold text-ink">{SHIPMENT_STATUS[t.status]?.label ?? t.status}</p>
            <p className="text-xs text-subtle">
              {formatDate(t.at, true)}
              {t.location && ` · ${t.location}`}
            </p>
            {t.note && <p className="mt-0.5 text-xs text-subtle">{t.note}</p>}
          </li>
        ))}
      </ol>
    </div>
  );
}
