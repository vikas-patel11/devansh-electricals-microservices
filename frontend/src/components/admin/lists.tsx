"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { RotateCw, Search } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";
import { OrderStatusBadge, PaymentSummary } from "@/components/account/order-parts";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useSession } from "@/hooks/use-session";
import { ApiClientError } from "@/lib/api/client";
import { adminApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatDate, formatPrice, fullName } from "@/lib/utils/format";
import { ORDER_STATUS, SHIPMENT_STATUS } from "@/lib/utils/status";
import type { AdminUser, Payment } from "@/types/api";
import { AdminPageHeader, RequireRole } from "./admin-shell";
import { PaymentActions, ShipmentActions } from "./fulfilment-actions";
import { StatusFilter, useUrlStatus } from "./status-filter";
import { AdminTable, TableMessage, Td } from "./table";

// ───────────────────────────────────────────────────────────────── Orders
export function AdminOrders() {
  const router = useRouter();
  const [status, setStatus] = useUrlStatus();
  const [page, setPage] = useState(0);
  const { data, isLoading, isError } = useQuery({
    queryKey: ["admin", "orders", status, page],
    queryFn: () => adminApi.orders(status, page),
    placeholderData: (prev) => prev,
  });

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader
        title="Orders"
        description="Every order and where it is in the fulfilment flow."
        crumbs={[{ href: "/admin/orders", label: "Orders" }]}
        actions={<StatusFilter value={status} onChange={(s) => { setPage(0); setStatus(s); }} options={ORDER_STATUS} />}
      />
      <AdminTable head={["Order", "Placed", "Items", "Status", "Total"]}>
        {isLoading ? (
          <TableMessage colSpan={5}>Loading…</TableMessage>
        ) : isError ? (
          <TableMessage colSpan={5}>Couldn&apos;t load orders.</TableMessage>
        ) : !data?.content.length ? (
          <TableMessage colSpan={5}>No orders{status ? " with this status" : " yet"}.</TableMessage>
        ) : (
          data.content.map((o) => (
            <tr key={o.id} className="cursor-pointer hover:bg-surface/60" onClick={() => router.push(`/admin/orders/${o.id}`)}>
              <Td>
                <Link href={`/admin/orders/${o.id}`} onClick={(e) => e.stopPropagation()} className="font-semibold text-navy hover:underline">
                  {o.orderNumber}
                </Link>
              </Td>
              <Td className="text-subtle">{formatDate(o.createdAt, true)}</Td>
              <Td className="tabular-nums">{o.itemCount}</Td>
              <Td>
                <OrderStatusBadge status={o.status} />
              </Td>
              <Td className="font-semibold tabular-nums">{formatPrice(o.totalAmount)}</Td>
            </tr>
          ))
        )}
      </AdminTable>
      {data && <Pagination className="mt-6" page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />}
    </RequireRole>
  );
}

// ───────────────────────────────────────────────────────────────── Shipments
export function AdminShipments() {
  const qc = useQueryClient();
  const [status, setStatus] = useUrlStatus();
  const [page, setPage] = useState(0);
  const { isAdmin } = useSession();
  const { data, isLoading, isError } = useQuery({
    queryKey: ["admin", "shipments", status, page],
    queryFn: () => adminApi.shipments(status, page),
    placeholderData: (prev) => prev,
  });

  return (
    <RequireRole roles={["ADMIN", "SELLER"]}>
      <AdminPageHeader
        title="Shipments"
        description="Dispatch confirmed orders and record tracking updates."
        crumbs={[{ href: "/admin/shipments", label: "Shipments" }]}
        actions={<StatusFilter value={status} onChange={(s) => { setPage(0); setStatus(s); }} options={SHIPMENT_STATUS} />}
      />
      <AdminTable head={["Shipment", "Order", "Ship to", "Courier / tracking", "Status", ""]} minWidth="58rem">
        {isLoading ? (
          <TableMessage colSpan={6}>Loading…</TableMessage>
        ) : isError ? (
          <TableMessage colSpan={6}>Couldn&apos;t load shipments.</TableMessage>
        ) : !data?.content.length ? (
          <TableMessage colSpan={6}>No shipments{status ? " with this status" : " yet"}.</TableMessage>
        ) : (
          data.content.map((s) => (
            <tr key={s.id} className="hover:bg-surface/60">
              <Td className="font-mono text-xs">{s.shipmentNumber}</Td>
              <Td>
                {isAdmin ? (
                  <Link href={`/admin/orders/${s.orderId}`} className="font-semibold text-navy hover:underline">{s.orderNumber}</Link>
                ) : (
                  <span className="font-semibold">{s.orderNumber}</span>
                )}
                <span className="block text-xs text-subtle">{s.itemCount} item(s)</span>
              </Td>
              <Td className="text-subtle">
                {s.recipientName}
                <span className="block text-xs">{s.city}, {s.pincode}</span>
              </Td>
              <Td>
                {s.trackingNumber ? (
                  <>
                    {s.courierName}
                    <span className="block font-mono text-xs text-subtle">{s.trackingNumber}</span>
                  </>
                ) : (
                  <span className="text-subtle">—</span>
                )}
              </Td>
              <Td>
                <StatusBadge label={SHIPMENT_STATUS[s.status].label} tone={SHIPMENT_STATUS[s.status].tone} />
              </Td>
              <Td className="text-right">
                <ShipmentActions shipment={s} onChanged={() => qc.invalidateQueries({ queryKey: ["admin", "shipments"] })} />
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      {data && <Pagination className="mt-6" page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />}
    </RequireRole>
  );
}

// ───────────────────────────────────────────────────────────────── Payments
/** Payment Service has no list endpoint, so payments are looked up by order id. */
export function AdminPayments() {
  const [input, setInput] = useState("");
  const [orderId, setOrderId] = useState<number | null>(null);
  const [payment, setPayment] = useState<Payment | null>(null);
  const lookup = useMutation({
    mutationFn: (id: number) => adminApi.paymentForOrder(id),
    onSuccess: setPayment,
    onError: (e) => {
      setPayment(null);
      if (!(e instanceof ApiClientError && e.status === 404)) applyServerErrors(e);
    },
  });

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader title="Payments" description="Check a payment's status, reconcile uncertain payments with the provider, and issue refunds." crumbs={[{ href: "/admin/payments", label: "Payments" }]} />
      <form
        className="mb-6 flex max-w-md gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          const n = Number(input);
          if (Number.isInteger(n) && n > 0) {
            setOrderId(n);
            lookup.mutate(n);
          }
        }}
      >
        <label htmlFor="pay-order" className="sr-only">Order ID</label>
        <Input id="pay-order" inputMode="numeric" placeholder="Order ID (number from the order URL)" value={input} onChange={(e) => setInput(e.target.value)} className="h-10 bg-white" />
        <Button type="submit" variant="outline" size="lg" disabled={lookup.isPending}>
          <Search aria-hidden /> Look up
        </Button>
      </form>
      <p className="mb-6 text-xs text-subtle">
        Payments stuck at <strong>Being verified</strong> (provider timed out) are also re-checked automatically every few minutes by Payment Service.
      </p>

      {orderId && !lookup.isPending && !payment && lookup.isError && (
        <p className="rounded-xl border border-line bg-white p-6 text-sm text-subtle">No payment exists for order #{orderId} yet — payment starts after its stock is reserved.</p>
      )}
      {payment && (
        <div className="grid gap-6 lg:grid-cols-[22rem_1fr]">
          <section className="space-y-4 rounded-xl border border-line bg-white p-5">
            <div className="flex items-center justify-between">
              <h2 className="text-sm font-bold text-navy">Order {payment.orderNumber}</h2>
              <Link href={`/admin/orders/${payment.orderId}`} className="text-xs font-semibold text-navy hover:underline">Open order</Link>
            </div>
            <PaymentSummary payment={payment} />
            <PaymentActions payment={payment} onChanged={setPayment} />
          </section>
          <section className="rounded-xl border border-line bg-white p-5">
            <h2 className="text-sm font-bold text-navy">History</h2>
            <ol className="mt-4 space-y-3 text-sm">
              {payment.history.map((h, i) => (
                <li key={i} className="flex flex-wrap items-start justify-between gap-2 border-b border-line pb-3 last:border-0">
                  <div>
                    <p className="font-semibold text-ink">{h.status}</p>
                    <p className="text-xs text-subtle">{h.detail}</p>
                  </div>
                  <p className="text-xs text-subtle">
                    {h.source} · {formatDate(h.at, true)}
                  </p>
                </li>
              ))}
            </ol>
          </section>
        </div>
      )}
    </RequireRole>
  );
}

// ───────────────────────────────────────────────────────────────── Customers
export function AdminCustomers() {
  const qc = useQueryClient();
  const { user } = useSession();
  const [page, setPage] = useState(0);
  const [target, setTarget] = useState<AdminUser | null>(null);
  const { data, isLoading, isError } = useQuery({ queryKey: ["admin", "users", page], queryFn: () => adminApi.users(page), placeholderData: (prev) => prev });

  const toggle = useMutation({
    mutationFn: (u: AdminUser) => (u.accountDisabled ? adminApi.enableUser(u.id) : adminApi.disableUser(u.id)),
    onSuccess: (u) => {
      toast.success(u.accountDisabled ? "Account suspended — active sessions revoked" : "Account re-enabled");
      qc.invalidateQueries({ queryKey: ["admin", "users"] });
    },
    onError: (e) => applyServerErrors(e),
    onSettled: () => setTarget(null),
  });

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader title="Customers & users" description="All registered accounts." crumbs={[{ href: "/admin/customers", label: "Customers" }]} />
      <AdminTable head={["Name", "Email", "Mobile", "Role", "Status", "Joined", ""]} minWidth="56rem">
        {isLoading ? (
          <TableMessage colSpan={7}>Loading…</TableMessage>
        ) : isError ? (
          <TableMessage colSpan={7}>Couldn&apos;t load users.</TableMessage>
        ) : !data?.content.length ? (
          <TableMessage colSpan={7}>No users yet.</TableMessage>
        ) : (
          data.content.map((u) => (
            <tr key={u.id} className="hover:bg-surface/60">
              <Td className="font-semibold text-ink">{fullName(u.firstName, u.lastName) || "—"}</Td>
              <Td className="text-subtle">{u.email}</Td>
              <Td className="text-subtle tabular-nums">{u.mobile}</Td>
              <Td>
                <StatusBadge label={u.role} tone={u.role === "ADMIN" ? "info" : u.role === "SELLER" ? "warning" : "neutral"} />
              </Td>
              <Td>
                {u.accountDisabled ? (
                  <StatusBadge label="Suspended" tone="danger" />
                ) : !u.emailVerified ? (
                  <StatusBadge label="Unverified" tone="warning" />
                ) : (
                  <StatusBadge label="Active" tone="success" />
                )}
              </Td>
              <Td className="whitespace-nowrap text-subtle">{formatDate(u.createdAt)}</Td>
              <Td className="text-right">
                {u.id !== user?.userId && (
                  <Button variant="ghost" size="sm" className={u.accountDisabled ? "" : "text-error hover:bg-red-50 hover:text-error"} onClick={() => setTarget(u)}>
                    {u.accountDisabled ? "Re-enable" : "Suspend"}
                  </Button>
                )}
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      {data && <Pagination className="mt-6" page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />}
      <ConfirmDialog
        open={target !== null}
        onOpenChange={(o) => !o && setTarget(null)}
        title={target?.accountDisabled ? `Re-enable ${target?.email}?` : `Suspend ${target?.email}?`}
        description={target?.accountDisabled ? "They will be able to sign in again." : "They are signed out everywhere immediately and can't sign in until re-enabled."}
        confirmLabel={target?.accountDisabled ? "Re-enable" : "Suspend"}
        destructive={!target?.accountDisabled}
        pending={toggle.isPending}
        onConfirm={() => target && toggle.mutate(target)}
      />
    </RequireRole>
  );
}

// ───────────────────────────────────────────────────────────────── Notifications
const NOTIF = { PENDING: { label: "Queued", tone: "info" }, SENT: { label: "Sent", tone: "success" }, FAILED: { label: "Retrying", tone: "warning" }, ABANDONED: { label: "Abandoned", tone: "danger" } } as const;

export function AdminNotifications() {
  const qc = useQueryClient();
  const [status, setStatus] = useUrlStatus();
  const [page, setPage] = useState(0);
  const { data, isLoading, isError } = useQuery({
    queryKey: ["admin", "notifications", status, page],
    queryFn: () => adminApi.notifications(status, page),
    placeholderData: (prev) => prev,
  });
  const retry = useMutation({
    mutationFn: (id: number) => adminApi.retryNotification(id),
    onSuccess: (n) => {
      toast[n.status === "SENT" ? "success" : "warning"](n.status === "SENT" ? "Notification sent" : `Still failing: ${n.lastError ?? "unknown error"}`);
      qc.invalidateQueries({ queryKey: ["admin", "notifications"] });
    },
    onError: (e) => applyServerErrors(e),
  });

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader
        title="Notifications"
        description="Emails/SMS queued by the order, payment and shipping flows."
        crumbs={[{ href: "/admin/notifications", label: "Notifications" }]}
        actions={<StatusFilter value={status} onChange={(s) => { setPage(0); setStatus(s); }} options={NOTIF} />}
      />
      <AdminTable head={["Template", "Recipient", "Channel", "Attempts", "Status", "Created", ""]} minWidth="60rem">
        {isLoading ? (
          <TableMessage colSpan={7}>Loading…</TableMessage>
        ) : isError ? (
          <TableMessage colSpan={7}>Couldn&apos;t load notifications.</TableMessage>
        ) : !data?.content.length ? (
          <TableMessage colSpan={7}>No notifications{status ? " with this status" : " yet"}.</TableMessage>
        ) : (
          data.content.map((n) => (
            <tr key={n.id} className="hover:bg-surface/60">
              <Td>
                <span className="font-medium text-ink">{n.templateKey}</span>
                {n.lastError && n.status !== "SENT" && <span className="block max-w-xs truncate text-xs text-error" title={n.lastError}>{n.lastError}</span>}
              </Td>
              <Td className="text-subtle">{n.recipient ?? `user #${n.userId}`}</Td>
              <Td>{n.channel}</Td>
              <Td className="tabular-nums">{n.attempts}</Td>
              <Td>
                <StatusBadge label={NOTIF[n.status].label} tone={NOTIF[n.status].tone} />
              </Td>
              <Td className="whitespace-nowrap text-subtle">{formatDate(n.createdAt, true)}</Td>
              <Td className="text-right">
                {(n.status === "FAILED" || n.status === "ABANDONED") && (
                  <Button variant="ghost" size="sm" disabled={retry.isPending} onClick={() => retry.mutate(n.id)}>
                    <RotateCw aria-hidden /> Retry
                  </Button>
                )}
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      {data && <Pagination className="mt-6" page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />}
    </RequireRole>
  );
}
