"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Eye, Loader2, Plus, Search, Trash2 } from "lucide-react";
import { useMemo, useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { PartyPicker } from "@/components/admin/shop/party-picker";
import { itemTitle, VariantPicker } from "@/components/admin/shop/variant-picker";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { addDays, formatDay, todayIso } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { cn } from "@/lib/utils";
import type { Inventory, Party, PaymentMode } from "@/types/api";

interface Line {
  item: Inventory;
  qty: string;
  cost: string;
  gst: string;
}

const PAY_MODES: { value: PaymentMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CARD", label: "Card" },
];

const toNum = (s: string) => (s.trim() === "" ? NaN : Number(s));

function NewPurchaseDialog({ onClose }: { onClose: () => void }) {
  const qc = useQueryClient();
  const [supplier, setSupplier] = useState<Party | null>(null);
  const [paid, setPaid] = useState("");
  const [payMode, setPayMode] = useState<PaymentMode>("CASH");
  const [withGst, setWithGst] = useState(false);
  const [invoice, setInvoice] = useState("");
  const [date, setDate] = useState(todayIso());
  const [note, setNote] = useState("");
  const [lines, setLines] = useState<Line[]>([]);
  const [error, setError] = useState<string | null>(null);

  const add = (item: Inventory) =>
    setLines((ls) =>
      ls.some((l) => l.item.variantId === item.variantId)
        ? ls
        : [...ls, { item, qty: "", cost: item.lastPurchaseCost != null ? String(item.lastPurchaseCost) : "", gst: String(item.gstPercentage ?? 18) }],
    );
  const update = (i: number, patch: Partial<Line>) => setLines((ls) => ls.map((l, j) => (j === i ? { ...l, ...patch } : l)));
  const totals = useMemo(() => {
    let taxable = 0;
    let gst = 0;
    for (const l of lines) {
      const t = (toNum(l.qty) || 0) * (toNum(l.cost) || 0);
      taxable += t;
      if (withGst) gst += (t * (toNum(l.gst) || 0)) / 100;
    }
    return { taxable, gst, grand: taxable + gst };
  }, [lines, withGst]);

  const save = useMutation({
    mutationFn: () =>
      shopApi.createPurchase({
        supplierId: supplier?.id,
        supplierInvoiceNumber: invoice.trim() || undefined,
        purchaseDate: date,
        note: note.trim() || undefined,
        items: lines.map((l) => ({ variantId: l.item.variantId, quantity: toNum(l.qty), unitCost: Math.round(toNum(l.cost) * 100) / 100, gstPercentage: withGst ? toNum(l.gst) : undefined })),
        withGst,
        amountPaid: paid.trim() ? Number(paid) : undefined,
        paymentMode: paid.trim() ? payMode : undefined,
      }),
    onSuccess: (p) => {
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success(`Purchase saved — ${p.itemCount} units added to stock`);
      onClose();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    if (!supplier) return setError("Choose the supplier (or add a new one)");
    if (paid.trim() && (!Number.isFinite(Number(paid)) || Number(paid) < 0 || Number(paid) > totals.grand + 0.001)) return setError("'Paid now' must be between 0 and the bill total");
    if (lines.length === 0) return setError("Add at least one item");
    const bad = lines.find((l) => !Number.isInteger(toNum(l.qty)) || toNum(l.qty) < 1 || !Number.isFinite(toNum(l.cost)) || toNum(l.cost) < 0 || (withGst && (!Number.isFinite(toNum(l.gst)) || toNum(l.gst) < 0)));
    if (bad) return setError(`${bad.item.sku}: enter a whole-number quantity, a cost and a GST rate`);
    setError(null);
    save.mutate();
  };

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">New purchase</DialogTitle>
          <DialogDescription>Goods received from a supplier. Stock goes up and each item&apos;s average cost is updated, so reports can show profit.</DialogDescription>
        </DialogHeader>
        <div className="grid gap-3 sm:grid-cols-3">
          <Field id="supplier" label="Supplier">
            <PartyPicker kind="SUPPLIER" label="Supplier" value={supplier} onChange={setSupplier} />
          </Field>
          <Field id="invoice" label="Supplier bill no. (optional)">
            <Input id="invoice" value={invoice} maxLength={80} onChange={(e) => setInvoice(e.target.value)} className="h-9" />
          </Field>
          <Field id="pdate" label="Date">
            <Input id="pdate" type="date" value={date} max={todayIso()} onChange={(e) => setDate(e.target.value || todayIso())} className="h-9" />
          </Field>
        </div>
        <label className={cn("flex cursor-pointer items-start gap-2.5 rounded-lg border px-3 py-2.5 text-sm", withGst ? "border-navy bg-navy/[0.04]" : "border-line")}>
          <input type="checkbox" className="mt-0.5 size-4 accent-[#102f59]" checked={withGst} onChange={(e) => setWithGst(e.target.checked)} />
          <span>
            <span className="font-semibold text-ink">Supplier charged GST</span>
            <span className="block text-xs text-subtle">{withGst ? "Enter cost before GST and the GST rate per item." : "Off: purchase recorded without GST."}</span>
          </span>
        </label>
        <VariantPicker onPick={add} showCost placeholder="Add an item: product, brand or SKU…" />
        <div className="overflow-x-auto rounded-lg border border-line">
          <table className="w-full min-w-[34rem] text-sm">
            <thead className="bg-surface text-left text-xs text-subtle uppercase">
              <tr>
                <th className="px-3 py-2 font-semibold">Item</th>
                <th className="px-2 py-2 font-semibold">Qty</th>
                <th className="px-2 py-2 font-semibold">{withGst ? "Cost / unit (before GST)" : "Cost / unit"}</th>
                {withGst && <th className="px-2 py-2 font-semibold">GST %</th>}
                <th className="px-3 py-2 text-right font-semibold">Amount</th>
                <th className="w-10" />
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {lines.length === 0 ? (
                <tr>
                  <td colSpan={withGst ? 6 : 5} className="px-3 py-8 text-center text-subtle">No items yet.</td>
                </tr>
              ) : (
                lines.map((l, i) => (
                  <tr key={l.item.variantId}>
                    <td className="px-3 py-2">
                      <p className="font-medium text-ink">{itemTitle(l.item)}</p>
                      <p className="text-xs text-subtle">{l.item.sku} · {l.item.availableQuantity} in stock</p>
                    </td>
                    <td className="px-2 py-2">
                      <Input aria-label={`Quantity for ${l.item.sku}`} inputMode="numeric" value={l.qty} onChange={(e) => update(i, { qty: e.target.value })} className="h-8 w-20" />
                    </td>
                    <td className="px-2 py-2">
                      <Input aria-label={`Cost for ${l.item.sku}`} inputMode="decimal" value={l.cost} onChange={(e) => update(i, { cost: e.target.value })} className="h-8 w-28" />
                    </td>
                    {withGst && (
                      <td className="px-2 py-2">
                        <Input aria-label={`GST rate for ${l.item.sku}`} inputMode="decimal" value={l.gst} onChange={(e) => update(i, { gst: e.target.value })} className="h-8 w-16" />
                      </td>
                    )}
                    <td className="px-3 py-2 text-right tabular-nums">{formatPrice((toNum(l.qty) || 0) * (toNum(l.cost) || 0))}</td>
                    <td className="pr-2">
                      <Button variant="ghost" size="icon-sm" aria-label={`Remove ${l.item.sku}`} onClick={() => setLines((ls) => ls.filter((_, j) => j !== i))}>
                        <Trash2 aria-hidden />
                      </Button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        <div className="grid gap-3 sm:grid-cols-3">
          <Field id="ppaid" label="Paid now (optional)" hint={`The rest goes on ${supplier?.name ?? "the supplier"}'s account`}>
            <Input id="ppaid" inputMode="decimal" value={paid} onChange={(e) => setPaid(e.target.value)} className="h-9" placeholder="0" />
          </Field>
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium">Paid by</legend>
            <div className="flex flex-wrap gap-1.5">
              {PAY_MODES.map((m) => (
                <button key={m.value} type="button" aria-pressed={payMode === m.value} onClick={() => setPayMode(m.value)}
                  className={cn("h-8 rounded-full border px-3 text-xs font-semibold", payMode === m.value ? "border-navy bg-navy text-white" : "border-line bg-white")}>{m.label}</button>
              ))}
            </div>
          </fieldset>
          <Field id="pnote" label="Note (optional)">
            <Input id="pnote" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} className="h-9" />
          </Field>
        </div>
        {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error">{error}</p>}
        <div className="flex items-center justify-between gap-3">
          <p className="text-sm text-subtle">
            {withGst && <>{formatPrice(totals.taxable)} + GST {formatPrice(totals.gst)} = </>}Total <span className="ml-1 text-lg font-extrabold text-navy tabular-nums">{formatPrice(totals.grand)}</span>
          </p>
          <div className="flex gap-2">
            <Button variant="outline" onClick={onClose}>Cancel</Button>
            <Button onClick={submit} disabled={save.isPending}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save purchase
            </Button>
          </div>
        </div>
      </DialogContent>
    </Dialog>
  );
}

function PurchaseDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const q = useQuery({ queryKey: ["admin", "shop", "purchase", id], queryFn: () => shopApi.purchase(id) });
  const p = q.data;
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Purchase #{id}</DialogTitle>
          <DialogDescription>
            {p ? `${p.supplierName}${p.supplierInvoiceNumber ? ` · bill ${p.supplierInvoiceNumber}` : ""} · ${formatDay(p.purchaseDate, true)}` : "Loading…"}
          </DialogDescription>
        </DialogHeader>
        <AdminTable head={["Item", "Qty", "Cost / unit", "Amount", "GST"]} minWidth="34rem">
          {q.isLoading ? (
            <TableMessage colSpan={5}>Loading…</TableMessage>
          ) : !p?.lines?.length ? (
            <TableMessage colSpan={5}>No lines.</TableMessage>
          ) : (
            p.lines.map((l) => (
              <tr key={l.variantId}>
                <Td>
                  <p className="font-medium">{[l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku}</p>
                  <p className="text-xs text-subtle">{l.sku}</p>
                </Td>
                <Td className="tabular-nums">{l.quantity}</Td>
                <Td className="tabular-nums">{formatPrice(l.unitCost)}</Td>
                <Td className="font-semibold tabular-nums">{formatPrice(l.lineTotal)}</Td>
                <Td className="tabular-nums text-subtle">{l.gstAmount != null ? `${formatPrice(l.gstAmount)} (${l.gstPercentage}%)` : "—"}</Td>
              </tr>
            ))
          )}
        </AdminTable>
        {p && (
          <p className="text-right text-sm text-subtle">
            {p.itemCount} units · {p.withGst ? <>{formatPrice(p.totalAmount)} + GST {formatPrice(p.gstAmount)} = </> : "without GST · "}<span className="font-bold text-navy">{formatPrice(p.grandTotal)}</span>
            {p.amountPaid != null && <> · paid {formatPrice(p.amountPaid)}</>}
          </p>
        )}
      </DialogContent>
    </Dialog>
  );
}

// Rendered only once RequireRole has the session, so "today" is never read while prerendering.
export default function PurchasesPage() {
  return (
    <RequireRole roles={["ADMIN", "SELLER"]}>
      <Purchases />
    </RequireRole>
  );
}

function Purchases() {
  const [from, setFrom] = useState(addDays(todayIso(), -89));
  const [to, setTo] = useState(todayIso());
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [viewing, setViewing] = useState<number | null>(null);

  const list = useQuery({
    queryKey: ["admin", "shop", "purchases", from, to, search, page],
    queryFn: () => shopApi.purchases({ from, to, search, page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  const pageTotal = (list.data?.content ?? []).reduce((s, p) => s + p.grandTotal, 0);

  return (
    <>
      <AdminPageHeader
        title="Purchases"
        description="Stock bought from suppliers. Each purchase adds stock and updates the item's average cost."
        crumbs={[{ href: "/admin/purchases", label: "Purchases" }]}
        actions={
          <Button onClick={() => setCreating(true)}>
            <Plus aria-hidden /> New purchase
          </Button>
        }
      />

      <div className="mb-3 flex flex-wrap items-end gap-3">
        <Field id="pf" label="From">
          <Input id="pf" type="date" value={from} max={to} onChange={(e) => { setFrom(e.target.value); setPage(0); }} className="h-9 bg-white" />
        </Field>
        <Field id="pt" label="To">
          <Input id="pt" type="date" value={to} min={from} max={todayIso()} onChange={(e) => { setTo(e.target.value); setPage(0); }} className="h-9 bg-white" />
        </Field>
        <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
          <label htmlFor="psearch" className="sr-only">Search supplier or bill number</label>
          <Input id="psearch" placeholder="Supplier or bill no." value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-9 w-56 bg-white" />
          <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
        </form>
      </div>

      <AdminTable head={["Date", "Supplier", "Supplier bill", "Units", "Amount (incl. GST)", "Paid", ""]}>
        {list.isLoading ? (
          <TableMessage colSpan={7}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={7}>Couldn&apos;t load purchases.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={7}>No purchases in this period.</TableMessage>
        ) : (
          list.data.content.map((p) => (
            <tr key={p.id} className="hover:bg-surface/60">
              <Td className="whitespace-nowrap">{formatDay(p.purchaseDate, true)}</Td>
              <Td className="font-medium">{p.supplierName}</Td>
              <Td className="text-subtle">{p.supplierInvoiceNumber ?? "—"}</Td>
              <Td className="tabular-nums">{p.itemCount}</Td>
              <Td className="font-semibold tabular-nums">{formatPrice(p.grandTotal)}</Td>
              <Td className="tabular-nums text-subtle">{p.amountPaid != null ? formatPrice(p.amountPaid) : "—"}</Td>
              <Td className="text-right">
                <Button variant="ghost" size="sm" onClick={() => setViewing(p.id)}><Eye aria-hidden /> View</Button>
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-subtle">
          {list.data ? `${list.data.totalElements} purchase(s) · this page ${formatPrice(pageTotal)}. See Sales reports for period totals.` : ""}
        </p>
        <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} />
      </div>

      {creating && <NewPurchaseDialog onClose={() => setCreating(false)} />}
      {viewing != null && <PurchaseDetail id={viewing} onClose={() => setViewing(null)} />}
    </>
  );
}
