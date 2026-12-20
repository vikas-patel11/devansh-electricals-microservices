"use client";

import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Eye, Plus, Search } from "lucide-react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { BillDetail, BillStatusBadge, PAYMENT_LABEL } from "@/components/admin/shop/bill-detail";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { addDays, formatDay, todayIso } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import type { SalesChannel } from "@/types/api";

const PAYMENT = PAYMENT_LABEL;

function BillsTab({ from, to, initialBill }: { from: string; to: string; initialBill?: number }) {
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [viewing, setViewing] = useState<number | null>(initialBill ?? null);
  const list = useQuery({
    queryKey: ["admin", "shop", "bills", from, to, search, page],
    queryFn: () => shopApi.bills({ from, to, search, page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  return (
    <>
      <form className="mb-3 flex max-w-md gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
        <label htmlFor="bsearch" className="sr-only">Search bills</label>
        <Input id="bsearch" placeholder="Bill no., customer name or phone" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-9 bg-white" />
        <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
      </form>
      <AdminTable head={["Bill", "Date", "Customer", "Payment", "Items", "Total", "Status", ""]}>
        {list.isLoading ? (
          <TableMessage colSpan={8}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={8}>Couldn&apos;t load bills.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={8}>No counter bills in this period.</TableMessage>
        ) : (
          list.data.content.map((b) => (
            <tr key={b.id} className={cn("hover:bg-surface/60", b.status === "VOIDED" && "text-subtle")}>
              <Td className="font-mono text-xs">{b.billNumber}</Td>
              <Td className="whitespace-nowrap">{formatDay(b.saleDate, true)}</Td>
              <Td>{b.customerName ?? <span className="text-subtle">Walk-in</span>}</Td>
              <Td>{PAYMENT[b.paymentMode] ?? b.paymentMode}</Td>
              <Td className="tabular-nums">{b.itemCount}</Td>
              <Td className={cn("font-semibold tabular-nums", b.status === "VOIDED" && "line-through")}>{formatPrice(b.totalAmount)}</Td>
              <Td><BillStatusBadge status={b.status} /></Td>
              <Td className="text-right"><Button variant="ghost" size="sm" onClick={() => setViewing(b.id)}><Eye aria-hidden /> View</Button></Td>
            </tr>
          ))
        )}
      </AdminTable>
      <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} className="mt-4" />
      {viewing != null && <BillDetail id={viewing} onClose={() => setViewing(null)} />}
    </>
  );
}

function LedgerTab({ from, to }: { from: string; to: string }) {
  const [channel, setChannel] = useState<"ALL" | SalesChannel>("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const list = useQuery({
    queryKey: ["admin", "shop", "ledger", from, to, channel, search, page],
    queryFn: () => shopApi.ledger({ from, to, channel, search, page, size: 25 }),
    placeholderData: keepPreviousData,
  });
  return (
    <>
      <div className="mb-3 flex flex-wrap items-center gap-3">
        <div className="flex gap-1.5" role="group" aria-label="Channel">
          {(["ALL", "ONLINE", "OFFLINE"] as const).map((c) => (
            <button key={c} type="button" aria-pressed={channel === c} onClick={() => { setChannel(c); setPage(0); }}
              className={cn("h-8 rounded-full border px-3 text-xs font-semibold", channel === c ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}>
              {c === "ALL" ? "All" : c === "ONLINE" ? "Online" : "Shop"}
            </button>
          ))}
        </div>
        <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
          <label htmlFor="lsearch" className="sr-only">Search product, brand or SKU</label>
          <Input id="lsearch" placeholder="Product, brand or SKU" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-9 w-56 bg-white" />
          <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
        </form>
      </div>
      <AdminTable head={["Date", "Channel", "Product / model", "Qty", "Rate", "GST", "Amount", "Ref"]} minWidth="56rem">
        {list.isLoading ? (
          <TableMessage colSpan={8}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={8}>Couldn&apos;t load sales.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={8}>No sales in this period.</TableMessage>
        ) : (
          list.data.content.map((l) => (
            <tr key={l.id} className={cn("hover:bg-surface/60", l.reversal && "bg-red-50/40")}>
              <Td className="whitespace-nowrap">{formatDay(l.saleDate, true)}</Td>
              <Td>
                <StatusBadge label={l.channel === "ONLINE" ? "Online" : "Shop"} tone={l.channel === "ONLINE" ? "info" : "neutral"} />
              </Td>
              <Td>
                <p className="font-medium">{[l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku}</p>
                <p className="text-xs text-subtle">
                  {[l.brandName, l.sku].filter(Boolean).join(" · ")}
                  {l.reversal && <span className="ml-1 font-semibold text-error">· cancelled</span>}
                </p>
              </Td>
              <Td className="tabular-nums">{l.quantity}</Td>
              <Td className="tabular-nums">{formatPrice(l.unitPrice)}</Td>
              <Td className="tabular-nums text-subtle">{formatPrice(l.gstAmount)}</Td>
              <Td className="font-semibold tabular-nums">{formatPrice(l.totalAmount)}</Td>
              <Td className="whitespace-nowrap">
                {l.orderId ? (
                  <Link href={`/admin/orders/${l.orderId}`} className="text-navy hover:underline">Order #{l.orderId}</Link>
                ) : l.offlineSaleId ? (
                  <span className="text-subtle">Bill #{l.offlineSaleId}</span>
                ) : "—"}
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      <p className="mt-2 text-xs text-subtle">Rate is before GST. Cancelled orders and bills appear as negative lines on the day they were cancelled.</p>
      <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} className="mt-4" />
    </>
  );
}

function SalesPageInner() {
  const params = useSearchParams();
  const billParam = Number(params.get("bill"));
  const initialBill = Number.isInteger(billParam) && billParam > 0 ? billParam : undefined;
  const [tab, setTab] = useState<"bills" | "ledger">("bills");
  const [from, setFrom] = useState(addDays(todayIso(), -29));
  const [to, setTo] = useState(todayIso());

  return (
    <>
      <AdminPageHeader
        title="Sales & bills"
        description="Shop counter bills, and every product sold — online and in the shop — line by line."
        crumbs={[{ href: "/admin/sales", label: "Sales & bills" }]}
        actions={
          <Link href="/admin/pos" className={buttonVariants({ variant: "cta" })}>
            <Plus aria-hidden /> New bill
          </Link>
        }
      />
      <div className="mb-4 flex flex-wrap items-end justify-between gap-3">
        <div className="flex gap-1 rounded-lg border border-line bg-white p-1" role="tablist">
          {([["bills", "Counter bills"], ["ledger", "All sales (online + shop)"]] as const).map(([k, label]) => (
            <button key={k} role="tab" aria-selected={tab === k} type="button" onClick={() => setTab(k)}
              className={cn("rounded-md px-3 py-1.5 text-sm font-semibold", tab === k ? "bg-navy text-white" : "text-ink hover:bg-surface")}>
              {label}
            </button>
          ))}
        </div>
        <div className="flex gap-3">
          <Field id="sf" label="From">
            <Input id="sf" type="date" value={from} max={to} onChange={(e) => setFrom(e.target.value)} className="h-9 bg-white" />
          </Field>
          <Field id="st" label="To">
            <Input id="st" type="date" value={to} min={from} max={todayIso()} onChange={(e) => setTo(e.target.value)} className="h-9 bg-white" />
          </Field>
        </div>
      </div>
      {tab === "bills" ? <BillsTab from={from} to={to} initialBill={initialBill} /> : <LedgerTab from={from} to={to} />}
    </>
  );
}

export default function SalesPage() {
  return (
    <Suspense>
      <SalesPageInner />
    </Suspense>
  );
}
