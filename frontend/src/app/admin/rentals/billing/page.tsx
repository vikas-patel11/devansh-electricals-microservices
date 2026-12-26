"use client";

import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { FileStack, IndianRupee, Loader2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { DateInput, day, InvoiceDialog, InvoiceStatusBadge, PaymentDialog, Pills, ReasonDialog, RK, useInvalidateRentals, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { ApiClientError } from "@/lib/api/client";
import { allRentalPages, rentalApi } from "@/lib/api/rental";
import { cn } from "@/lib/utils";
import { todayIso } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import { MODE_LABEL, monthLabel, rentCycleMonth } from "@/lib/utils/rental";
import type { InvoiceStatus } from "@/types/rental";

type InvoiceFilter = "OPEN" | "OVERDUE" | "PAID" | "ALL";

function GenerateDialog({ onClose }: { onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const [month, setMonth] = useState(todayIso().slice(0, 7));
  const run = useMutation({
    mutationFn: () => rentalApi.generate(month),
    onSuccess: (r) => {
      invalidate();
      const message = `${monthLabel(r.month)}: ${r.created} invoice(s) raised${r.skipped ? `, ${r.skipped} skipped` : ""}${r.failed ? `, ${r.failed} failed (see logs)` : ""}`;
      if (r.failed) toast.error(message);
      else toast.success(message);
      onClose();
    },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not raise invoices"),
  });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Raise rent invoices</DialogTitle>
          <DialogDescription>Raises one invoice per active lease for the cycle starting in the selected month, once that cycle has begun. Existing calendar invoices stay unchanged; any gap before the next cycle is not billed automatically. Current cycles are checked every night.</DialogDescription>
        </DialogHeader>
        <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); run.mutate(); }}>
          <Field id="gen-month" label="Month"><Input id="gen-month" type="month" value={month} onChange={(e) => setMonth(e.target.value)} required /></Field>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={run.isPending || !month}>{run.isPending && <Loader2 className="animate-spin" aria-hidden />} Raise invoices</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function Billing() {
  const invalidate = useInvalidateRentals();
  const [view, setView] = useState<"invoices" | "payments">("invoices");
  const [filter, setFilter] = useState<InvoiceFilter>("OPEN");
  const [month, setMonth] = useState("");
  const [propertyId, setPropertyId] = useState("");
  const [page, setPage] = useState(0);
  const [from, setFrom] = useState(`${todayIso().slice(0, 7)}-01`);
  const [to, setTo] = useState(todayIso());
  const [paying, setPaying] = useState(false);
  const [generating, setGenerating] = useState(false);
  const [invoiceId, setInvoiceId] = useState<number | null>(null);
  const [voiding, setVoiding] = useState<number | null>(null);

  const properties = useQuery({ queryKey: [...RK, "properties"], queryFn: rentalApi.properties });
  const invoices = useQuery({
    queryKey: [...RK, "invoices", "ordered", filter, month, propertyId],
    queryFn: () => allRentalPages((page) => rentalApi.invoices({
      status: filter === "OVERDUE" || filter === "PAID" ? (filter as InvoiceStatus) : undefined,
      openOnly: filter === "OPEN",
      month: month || undefined,
      propertyId: propertyId ? Number(propertyId) : undefined,
      page,
      size: 100,
    })),
    placeholderData: keepPreviousData,
    enabled: view === "invoices",
  });
  const payments = useQuery({
    queryKey: [...RK, "payments", from, to, page],
    queryFn: () => rentalApi.payments({ from, to, includeVoided: true, page, size: 25 }),
    placeholderData: keepPreviousData,
    enabled: view === "payments",
  });
  const invoiceOrder = useRowOrder("rental-invoices-order", invoices.data ?? []);
  const visibleInvoices = invoiceOrder.sorted.slice(page * 25, (page + 1) * 25);
  const invoicePages = Math.ceil(invoiceOrder.sorted.length / 25);

  return (
    <>
      <AdminPageHeader
        title="Rent invoices & payments"
        description="Every rent invoice and charge, and every payment received, across all properties."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/billing", label: "Billing" }]}
        actions={
          <>
            <Button variant="outline" onClick={() => setGenerating(true)}><FileStack aria-hidden /> Raise invoices</Button>
            <Button onClick={() => setPaying(true)}><IndianRupee aria-hidden /> Record rent</Button>
          </>
        }
      />
      <div className="mb-3 flex flex-wrap items-end gap-3">
        <Pills label="View" value={view} onChange={(v) => { setView(v); setPage(0); }} options={[{ value: "invoices", label: "Invoices" }, { value: "payments", label: "Payments" }]} />
        {view === "invoices" ? (
          <>
            <Pills label="Invoice status" value={filter} onChange={(f) => { setFilter(f); setPage(0); }} options={[
              { value: "OPEN", label: "Unpaid" }, { value: "OVERDUE", label: "Overdue" }, { value: "PAID", label: "Paid" }, { value: "ALL", label: "All" },
            ]} />
            <Field id="bill-month" label="Cycle start month" className="w-40">
              <Input id="bill-month" type="month" value={month} onChange={(e) => { setMonth(e.target.value); setPage(0); }} className="h-9 bg-white" />
            </Field>
            <Field id="bill-prop" label="Property" className="w-52">
              <NativeSelect id="bill-prop" value={propertyId} onChange={(e) => { setPropertyId(e.target.value); setPage(0); }} className="h-9">
                <option value="">All properties</option>
                {(properties.data ?? []).map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
              </NativeSelect>
            </Field>
          </>
        ) : (
          <>
            <Field id="pay-from" label="From" className="w-40"><DateInput id="pay-from" value={from} onChange={(e) => { setFrom(e.target.value); setPage(0); }} className="h-9 bg-white" /></Field>
            <Field id="pay-to" label="To" className="w-40"><DateInput id="pay-to" value={to} onChange={(e) => { setTo(e.target.value); setPage(0); }} className="h-9 bg-white" /></Field>
          </>
        )}
      </div>

      {view === "invoices" ? (
        <>
          <p className="mb-2 text-xs text-subtle">Drag ⋮⋮ to reorder rows on this page. Order is saved in this browser.</p>
          <AdminTable head={["Invoice", "Tenant / unit", "For", "Due", "Total", "Balance", "Status"]} minWidth="58rem">
            {invoices.isLoading ? <TableMessage colSpan={7}>Loading…</TableMessage> : invoices.isError ? <TableMessage colSpan={7}>Could not load invoices. Please try again.</TableMessage> : !visibleInvoices.length ? <TableMessage colSpan={7}>No invoices match.</TableMessage> : visibleInvoices.map((i) => (
              <tr key={i.id} draggable={!invoices.isPlaceholderData} onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; invoiceOrder.setDragging(i.id); }}
                onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); invoiceOrder.drop(i.id); }} onDragEnd={() => invoiceOrder.setDragging(null)}
                className={cn("cursor-pointer hover:bg-surface", i.status === "CANCELLED" && "opacity-50")} onClick={() => setInvoiceId(i.id)}>
                <Td className="font-mono text-xs"><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span>{i.invoiceNumber}</Td>
                <Td>
                  <Link href={`/admin/rentals/leases/${i.leaseId}`} onClick={(e) => e.stopPropagation()} className="font-medium text-navy hover:underline">{i.tenantName}</Link>
                  <span className="block text-xs text-subtle">{i.unitNumber}, {i.propertyName}</span>
                </Td>
                <Td>{i.type === "RENT" && i.periodStart && i.periodEnd ? monthLabel(rentCycleMonth(i.periodStart, i.periodEnd)) : i.description}{i.type === "RENT" && i.periodStart && i.periodEnd && <span className="block whitespace-nowrap text-xs text-subtle">{day(i.periodStart)} – {day(i.periodEnd)}</span>}</Td>
                <Td className="whitespace-nowrap">{day(i.dueDate)}{i.daysOverdue > 0 && i.balance > 0 && <span className="block text-xs font-semibold text-error">{i.daysOverdue} days late</span>}</Td>
                <Td className="tabular-nums">{formatPrice(i.totalAmount)}</Td>
                <Td className="font-semibold tabular-nums">{i.balance > 0 ? formatPrice(i.balance) : "—"}</Td>
                <Td><InvoiceStatusBadge status={i.status} /></Td>
              </tr>
            ))}
          </AdminTable>
          <Pagination className="mt-4" page={page} totalPages={invoicePages} onPageChange={setPage} />
        </>
      ) : (
        <>
          <AdminTable head={["Receipt", "Received", "Tenant / unit", "Mode", "Reference", "Amount", ""]} minWidth="58rem">
            {payments.isLoading ? <TableMessage colSpan={7}>Loading…</TableMessage> : !payments.data?.content.length ? <TableMessage colSpan={7}>No payments in this period.</TableMessage> : payments.data.content.map((p) => (
              <tr key={p.id} className={cn(p.voided && "opacity-50")}>
                <Td className="font-mono text-xs">{p.receiptNumber}{p.voided && <span className="block font-sans text-error">Voided</span>}</Td>
                <Td className="whitespace-nowrap">{day(p.receivedOn)}</Td>
                <Td>
                  <Link href={`/admin/rentals/leases/${p.leaseId}`} className="font-medium text-navy hover:underline">{p.tenantName}</Link>
                  <span className="block text-xs text-subtle">{p.unitNumber}, {p.propertyName}</span>
                </Td>
                <Td>{MODE_LABEL[p.mode]}</Td>
                <Td className="text-subtle">{p.reference ?? "—"}</Td>
                <Td className="font-semibold tabular-nums">{formatPrice(p.amount)}</Td>
                <Td>{!p.voided && <Button size="sm" variant="ghost" onClick={() => setVoiding(p.id)}>Void</Button>}</Td>
              </tr>
            ))}
          </AdminTable>
          <Pagination className="mt-4" page={page} totalPages={payments.data?.totalPages ?? 0} onPageChange={setPage} />
        </>
      )}

      {paying && <PaymentDialog onClose={() => setPaying(false)} />}
      {generating && <GenerateDialog onClose={() => setGenerating(false)} />}
      {invoiceId && <InvoiceDialog id={invoiceId} onClose={() => setInvoiceId(null)} />}
      {voiding && (
        <ReasonDialog title="Void this payment?" description="Use for a payment entered by mistake or a bounced cheque. The invoices it paid become due again." confirmLabel="Void payment" destructive
          onClose={() => setVoiding(null)}
          onSubmit={async (reason) => { await rentalApi.voidPayment(voiding, reason); invalidate(); toast.success("Payment voided"); }} />
      )}
    </>
  );
}

export default function RentalBillingPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Billing />
    </RequireRole>
  );
}
