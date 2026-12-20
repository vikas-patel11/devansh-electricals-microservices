"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Ban, FileText, Loader2, Printer, Undo2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useSession } from "@/hooks/use-session";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatDay } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatDate, formatPrice } from "@/lib/utils/format";
import { stateName } from "@/lib/utils/gst";
import type { OfflineSale, RefundMode } from "@/types/api";
import { printBill, printCreditNote } from "./bill-receipt";
import { useShopSettings } from "./use-shop-settings";

export const PAYMENT_LABEL: Record<string, string> = { CASH: "Cash", UPI: "UPI", CARD: "Card", BANK_TRANSFER: "Bank", CREDIT: "Credit (udhaar)", ACCOUNT: "Adjusted in account" };

export function BillStatusBadge({ status }: { status: OfflineSale["status"] }) {
  switch (status) {
    case "VOIDED":
      return <StatusBadge label="Cancelled" tone="danger" />;
    case "RETURNED":
      return <StatusBadge label="Returned" tone="neutral" />;
    case "PARTIALLY_RETURNED":
      return <StatusBadge label="Part returned" tone="warning" />;
    default:
      return <StatusBadge label="Completed" tone="success" />;
  }
}

const REFUND_MODES: { value: RefundMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CARD", label: "Card" },
  { value: "ACCOUNT", label: "Adjust in udhaar" },
];

function ReturnForm({ bill, onDone }: { bill: OfflineSale; onDone: () => void }) {
  const qc = useQueryClient();
  const returnable = (bill.lines ?? []).filter((l) => !l.reversal && (l.returnableQuantity ?? 0) > 0);
  const [qty, setQty] = useState<Record<number, string>>({});
  const [mode, setMode] = useState<RefundMode>(bill.customerId && bill.paymentMode === "CREDIT" ? "ACCOUNT" : "CASH");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);

  const chosen = returnable
    .map((l) => ({ line: l, q: Number(qty[l.id] || 0) }))
    .filter((x) => x.q > 0);
  const value = chosen.reduce((s, x) => s + (x.line.totalAmount / x.line.quantity) * x.q, 0);

  const save = useMutation({
    mutationFn: () => shopApi.returnItems(bill.id, { refundMode: mode, reason: reason.trim(), items: chosen.map((x) => ({ saleLineId: x.line.id, quantity: x.q })) }),
    onSuccess: (b) => {
      qc.setQueryData(["admin", "shop", "bill", bill.id], b);
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      const last = b.returns?.[b.returns.length - 1];
      toast.success(`Return ${last?.returnNumber ?? ""} saved — items back in stock`);
      onDone();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    if (chosen.length === 0) return setError("Enter how many of each item came back");
    const over = chosen.find((x) => !Number.isInteger(x.q) || x.q > (x.line.returnableQuantity ?? 0));
    if (over) return setError(`${over.line.sku}: at most ${over.line.returnableQuantity} can be returned`);
    if (!reason.trim()) return setError("Give a reason");
    setError(null);
    save.mutate();
  };

  return (
    <form className="space-y-3 rounded-lg border border-amber-200 bg-amber-50/40 p-3" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      <p className="text-sm font-semibold text-ink">Which items came back?</p>
      <AdminTable head={["Item", "Sold", "Can return", "Returning"]} minWidth="30rem">
        {returnable.map((l) => (
          <tr key={l.id}>
            <Td><p className="font-medium">{[l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku}</p><p className="text-xs text-subtle">{l.sku}</p></Td>
            <Td className="tabular-nums">{l.quantity}</Td>
            <Td className="tabular-nums">{l.returnableQuantity}</Td>
            <Td>
              <Input aria-label={`Return quantity for ${l.sku}`} inputMode="numeric" value={qty[l.id] ?? ""} placeholder="0"
                onChange={(e) => setQty((m) => ({ ...m, [l.id]: e.target.value }))} className="h-8 w-20 bg-white" />
            </Td>
          </tr>
        ))}
      </AdminTable>
      <fieldset>
        <legend className="mb-1.5 text-sm font-medium">Refund</legend>
        <div className="flex flex-wrap gap-1.5">
          {REFUND_MODES.filter((m) => m.value !== "ACCOUNT" || bill.customerId).map((m) => (
            <button key={m.value} type="button" aria-pressed={mode === m.value} onClick={() => setMode(m.value)}
              className={cn("h-8 rounded-full border px-3 text-xs font-semibold", mode === m.value ? "border-navy bg-navy text-white" : "border-line bg-white")}>{m.label}</button>
          ))}
        </div>
      </fieldset>
      <Field id="ret-reason" label="Reason">
        <Input id="ret-reason" value={reason} maxLength={255} onChange={(e) => setReason(e.target.value)} className="h-9 bg-white" placeholder="e.g. Damaged, wrong size, not needed" />
      </Field>
      {error && <p role="alert" className="text-sm font-medium text-error">{error}</p>}
      <div className="flex items-center justify-between gap-2">
        <p className="text-sm text-subtle">Refund value <span className="font-bold text-navy tabular-nums">{formatPrice(value)}</span></p>
        <div className="flex gap-2">
          <Button type="button" variant="outline" onClick={onDone}>Cancel</Button>
          <Button type="submit" disabled={save.isPending}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save return</Button>
        </div>
      </div>
    </form>
  );
}

/** A counter bill: lines, totals, returns (credit notes), print, return items, cancel. */
export function BillDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const qc = useQueryClient();
  const { isAdmin } = useSession();
  const settings = useShopSettings();
  const q = useQuery({ queryKey: ["admin", "shop", "bill", id], queryFn: () => shopApi.bill(id) });
  const [mode, setMode] = useState<"view" | "return" | "void">("view");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const cancel = useMutation({
    mutationFn: () => shopApi.voidBill(id, reason.trim()),
    onSuccess: (b) => {
      qc.setQueryData(["admin", "shop", "bill", id], b);
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success(`Bill ${b.billNumber} cancelled — stock returned`);
      setMode("view");
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  const b = q.data;
  const lines = (b?.lines ?? []).filter((l) => !l.reversal);
  const canReturn = b && b.status !== "VOIDED" && b.status !== "RETURNED" && lines.some((l) => (l.returnableQuantity ?? 0) > 0);
  const print = (fn: () => boolean) => { if (!fn()) toast.error("Allow pop-ups to print"); };
  const due = b && b.paymentMode === "CREDIT" ? Math.max(0, b.totalAmount - b.amountPaid) : 0;

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="flex flex-wrap items-center gap-2 font-heading text-navy">
            {b?.billNumber ?? "Bill"} {b && <BillStatusBadge status={b.status} />}
            {b && <StatusBadge label={b.withGst ? "GST invoice" : "Without GST"} tone={b.withGst ? "info" : "neutral"} />}
          </DialogTitle>
          <DialogDescription>
            {b
              ? [formatDay(b.saleDate, true), PAYMENT_LABEL[b.paymentMode] ?? b.paymentMode, b.customerName ?? "Walk-in", b.customerPhone, b.customerGstin && `GSTIN ${b.customerGstin}`,
                  b.placeOfSupply && `Supply: ${stateName(b.placeOfSupply)}`].filter(Boolean).join(" · ")
              : "Loading…"}
          </DialogDescription>
        </DialogHeader>
        {b?.status === "VOIDED" && <p className="rounded-lg bg-red-50 px-3 py-2 text-sm text-error">Cancelled {formatDate(b.voidedAt, true)}: {b.voidReason}</p>}
        <AdminTable head={["Item", "HSN", "Qty", "Returned", b?.withGst === false ? "Rate" : "Rate (incl. GST)", "Amount"]} minWidth="36rem">
          {q.isLoading ? (
            <TableMessage colSpan={6}>Loading…</TableMessage>
          ) : (
            lines.map((l) => {
              const back = l.quantity - (l.returnableQuantity ?? l.quantity);
              return (
                <tr key={l.id}>
                  <Td><p className="font-medium">{[l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku}</p><p className="text-xs text-subtle">{[l.brandName, l.sku].filter(Boolean).join(" · ")}</p></Td>
                  <Td className="font-mono text-xs">{l.hsnCode ?? "—"}</Td>
                  <Td className="tabular-nums">{l.quantity}</Td>
                  <Td className="tabular-nums text-subtle">{b?.status === "VOIDED" ? "—" : back > 0 ? back : ""}</Td>
                  <Td className="tabular-nums">{formatPrice(l.totalAmount / l.quantity)}</Td>
                  <Td className="font-semibold tabular-nums">{formatPrice(l.totalAmount)}</Td>
                </tr>
              );
            })
          )}
        </AdminTable>
        {b && (
          <dl className="ml-auto w-72 space-y-1 text-sm">
            {b.withGst ? (
              <>
                <div className="flex justify-between text-subtle"><dt>Taxable value</dt><dd className="tabular-nums">{formatPrice(b.taxableAmount)}</dd></div>
                <div className="flex justify-between text-subtle"><dt>GST {b.interState ? "(IGST)" : "(CGST + SGST)"}</dt><dd className="tabular-nums">{formatPrice(b.gstAmount)}</dd></div>
              </>
            ) : (
              <div className="flex justify-between text-subtle"><dt>GST</dt><dd>Not charged</dd></div>
            )}
            <div className="flex justify-between font-bold text-navy"><dt>Total</dt><dd className="tabular-nums">{formatPrice(b.totalAmount)}</dd></div>
            {b.paymentMode === "CREDIT" && (
              <>
                <div className="flex justify-between text-subtle"><dt>Paid at counter</dt><dd className="tabular-nums">{formatPrice(b.amountPaid)}</dd></div>
                <div className="flex justify-between font-semibold text-amber-700"><dt>Put on account</dt><dd className="tabular-nums">{formatPrice(due)}</dd></div>
              </>
            )}
            {b.returnedAmount > 0 && <div className="flex justify-between text-subtle"><dt>Returned</dt><dd className="tabular-nums">− {formatPrice(b.returnedAmount)}</dd></div>}
          </dl>
        )}

        {(b?.returns ?? []).length > 0 && (
          <div>
            <h3 className="mb-2 text-sm font-bold text-navy">Returns (credit notes)</h3>
            <ul className="space-y-2">
              {b!.returns!.map((r) => (
                <li key={r.id} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-line px-3 py-2 text-sm">
                  <span>
                    <span className="font-mono text-xs font-semibold">{r.returnNumber}</span> · {formatDay(r.returnDate, true)} · {r.itemCount} item{r.itemCount === 1 ? "" : "s"} ·{" "}
                    <strong className="tabular-nums">{formatPrice(r.totalAmount)}</strong> · {PAYMENT_LABEL[r.refundMode] ?? r.refundMode}
                    {r.reason && <span className="text-subtle"> · {r.reason}</span>}
                  </span>
                  <Button variant="ghost" size="sm" onClick={() => print(() => printCreditNote(b!, r, settings.data))}><FileText aria-hidden /> Credit note</Button>
                </li>
              ))}
            </ul>
          </div>
        )}

        {mode === "return" && b ? (
          <ReturnForm bill={b} onDone={() => setMode("view")} />
        ) : mode === "void" ? (
          <form className="space-y-3 rounded-lg border border-red-200 bg-red-50/50 p-3" onSubmit={(e) => { e.preventDefault(); if (!reason.trim()) return setError("Give a reason"); setError(null); cancel.mutate(); }}>
            <Field id="void-reason" label="Why is this bill being cancelled?" error={error ?? undefined} hint="Items not already returned go back into stock, and the sale is removed from today's totals. Use Return items if only some items came back.">
              <Input id="void-reason" value={reason} maxLength={255} onChange={(e) => setReason(e.target.value)} autoFocus className="h-9 bg-white" />
            </Field>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setMode("view")}>Keep bill</Button>
              <Button type="submit" variant="destructive" disabled={cancel.isPending}>{cancel.isPending && <Loader2 className="animate-spin" aria-hidden />} Cancel bill</Button>
            </div>
          </form>
        ) : (
          b && (
            <div className="flex flex-wrap justify-end gap-2">
              {isAdmin && b.status !== "VOIDED" && b.status !== "RETURNED" && (
                <Button variant="outline" onClick={() => setMode("void")}><Ban aria-hidden /> Cancel bill</Button>
              )}
              {canReturn && <Button variant="outline" onClick={() => setMode("return")}><Undo2 aria-hidden /> Return items</Button>}
              <Button onClick={() => print(() => printBill(b, settings.data))}><Printer aria-hidden /> Print invoice</Button>
            </div>
          )
        )}
      </DialogContent>
    </Dialog>
  );
}
