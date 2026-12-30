"use client";

import { useQuery } from "@tanstack/react-query";
import { AlertTriangle, ArrowRight, Boxes, CreditCard, ShoppingBag, Truck, Users, type LucideIcon } from "lucide-react";
import Link from "next/link";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { OrderStatusBadge } from "@/components/account/order-parts";
import { Skeleton } from "@/components/ui/skeleton";
import { useSession } from "@/hooks/use-session";
import { adminApi, inventoryApi } from "@/lib/api/endpoints";
import { formatDate, formatPrice } from "@/lib/utils/format";

function Stat({ label, value, icon: Icon, href, loading, tone = "navy" }: { label: string; value?: number; icon: LucideIcon; href: string; loading: boolean; tone?: "navy" | "orange" | "red" }) {
  const toneCls = tone === "orange" ? "bg-orange/10 text-orange-dark" : tone === "red" ? "bg-red-50 text-error" : "bg-navy/[0.06] text-navy";
  return (
    <Link href={href} className="group rounded-xl border border-line bg-white p-5 transition hover:border-navy/30 hover:shadow-sm">
      <div className="flex items-center justify-between">
        <p className="text-sm font-medium text-subtle">{label}</p>
        <span className={`flex size-9 items-center justify-center rounded-lg ${toneCls}`}>
          <Icon className="size-4" aria-hidden />
        </span>
      </div>
      {loading ? <Skeleton className="mt-3 h-8 w-16" /> : <p className="mt-2 font-heading text-3xl font-extrabold text-ink tabular-nums">{value ?? "—"}</p>}
      <p className="mt-2 inline-flex items-center gap-1 text-xs font-semibold text-navy opacity-0 transition group-hover:opacity-100">
        Open <ArrowRight className="size-3" aria-hidden />
      </p>
    </Link>
  );
}

export default function AdminDashboard() {
  const { isAdmin, user } = useSession();

  const orders = useQuery({ queryKey: ["admin", "orders", "count"], queryFn: () => adminApi.orders(undefined, 0, 6), enabled: isAdmin });
  const awaitingPayment = useQuery({ queryKey: ["admin", "orders", "PAYMENT_PROCESSING", "count"], queryFn: () => adminApi.orders("PAYMENT_PROCESSING", 0, 1), enabled: isAdmin });
  const customers = useQuery({ queryKey: ["admin", "users", "count"], queryFn: () => adminApi.users(0, 1), enabled: isAdmin });
  const toDispatch = useQuery({ queryKey: ["admin", "shipments", "CREATED", "count"], queryFn: () => adminApi.shipments("CREATED", 0, 1), enabled: Boolean(user) });
  const lowStock = useQuery({ queryKey: ["admin", "low-stock"], queryFn: inventoryApi.lowStock, enabled: Boolean(user) });

  return (
    <>
      <AdminPageHeader title={`Welcome, ${user?.firstName ?? ""}`} description="What needs your attention today." />

      <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-4">
        {isAdmin && <Stat label="Total orders" value={orders.data?.totalElements} icon={ShoppingBag} href="/admin/orders" loading={orders.isLoading} />}
        {isAdmin && <Stat label="Payments to confirm" value={awaitingPayment.data?.totalElements} icon={CreditCard} href="/admin/orders?status=PAYMENT_PROCESSING" loading={awaitingPayment.isLoading} tone="orange" />}
        <Stat label="Ready to dispatch" value={toDispatch.data?.totalElements} icon={Truck} href="/admin/shipments?status=CREATED" loading={toDispatch.isLoading} tone="orange" />
        <Stat label="Low-stock variants" value={lowStock.data?.length} icon={Boxes} href="/admin/inventory" loading={lowStock.isLoading} tone="red" />
        {isAdmin && <Stat label="Registered users" value={customers.data?.totalElements} icon={Users} href="/admin/customers" loading={customers.isLoading} />}
      </div>

      <div className="mt-8 grid gap-6 xl:grid-cols-[1.5fr_1fr]">
        {isAdmin && (
          <section>
            <div className="mb-3 flex items-center justify-between">
              <h2 className="text-base font-bold text-navy">Recent orders</h2>
              <Link href="/admin/orders" className="text-sm font-semibold text-navy hover:underline">
                View all
              </Link>
            </div>
            <AdminTable head={["Order", "Placed", "Status", "Total"]} minWidth="32rem">
              {orders.isLoading ? (
                <TableMessage colSpan={4}>Loading…</TableMessage>
              ) : !orders.data?.content.length ? (
                <TableMessage colSpan={4}>No orders yet.</TableMessage>
              ) : (
                orders.data.content.map((o) => (
                  <tr key={o.id} className="hover:bg-surface/60">
                    <Td>
                      <Link href={`/admin/orders/${o.id}`} className="font-semibold text-navy hover:underline">
                        {o.orderNumber}
                      </Link>
                    </Td>
                    <Td className="text-subtle">{formatDate(o.createdAt, true)}</Td>
                    <Td>
                      <OrderStatusBadge status={o.status} />
                    </Td>
                    <Td className="font-semibold tabular-nums">{formatPrice(o.totalAmount)}</Td>
                  </tr>
                ))
              )}
            </AdminTable>
          </section>
        )}

        <section>
          <div className="mb-3 flex items-center justify-between">
            <h2 className="text-base font-bold text-navy">Low stock</h2>
            <Link href="/admin/inventory" className="text-sm font-semibold text-navy hover:underline">
              Manage stock
            </Link>
          </div>
          <div className="rounded-xl border border-line bg-white">
            {lowStock.isLoading ? (
              <Skeleton className="m-4 h-24" />
            ) : !lowStock.data?.length ? (
              <p className="p-6 text-center text-sm text-subtle">Every active variant is above its low-stock threshold.</p>
            ) : (
              <ul className="divide-y divide-line">
                {lowStock.data.slice(0, 8).map((s) => (
                  <li key={s.variantId} className="flex items-center justify-between gap-3 px-4 py-3 text-sm">
                    <span className="flex items-center gap-2">
                      <AlertTriangle className="size-4 text-orange" aria-hidden />
                      <span className="font-mono text-xs">{s.sku}</span>
                    </span>
                    <span className="font-semibold tabular-nums">
                      {s.availableQuantity} <span className="text-xs font-normal text-subtle">/ min {s.lowStockThreshold}</span>
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        </section>
      </div>
    </>
  );
}
