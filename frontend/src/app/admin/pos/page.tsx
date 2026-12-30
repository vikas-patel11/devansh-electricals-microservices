"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Loader2, Minus, Plus, Printer, ReceiptText, Trash2 } from "lucide-react";
import Link from "next/link";
import { useMemo, useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { printBill } from "@/components/admin/shop/bill-receipt";
import { PartyPicker } from "@/components/admin/shop/party-picker";
import { useShopSettings } from "@/components/admin/shop/use-shop-settings";
import { itemTitle, priceInclGst, VariantPicker } from "@/components/admin/shop/variant-picker";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { todayIso } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { GST_STATES, GSTIN_PATTERN } from "@/lib/utils/gst";
import type { Inventory, OfflineSale, Party, PaymentMode } from "@/types/api";

interface Line {
  item: Inventory;
  qty: string;
  /** Per unit, as charged (GST included on a GST bill). */
  price: string;
  /** True once the cashier types a rate; untouched rates follow the GST switch. */
  priceEdited: boolean;
}

/** Default counter rate: selling price, plus GST when the bill is a GST bill. */
function defaultRate(item: Inventory, withGst: boolean): string {
  const p = withGst ? priceInclGst(item) : item.sellingPrice;
  return p != null ? String(Math.round(p * 100) / 100) : "";
}

const PAYMENT_MODES: { value: PaymentMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "CARD", label: "Card" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CREDIT", label: "Credit (udhaar)" },
];

const toNum = (s: string) => (s.trim() === "" ? NaN : Number(s));

// Rendered only once RequireRole has the session, so "today" is never read while prerendering.
export default function CounterBillingPage() {
  return (
    <RequireRole roles={["ADMIN", "SELLER"]}>
      <CounterBilling />
    </RequireRole>
  );
}

function CounterBilling() {
  const qc = useQueryClient();
  const [lines, setLines] = useState<Line[]>([]);
  const [customerName, setCustomerName] = useState("");
  const [customerPhone, setCustomerPhone] = useState("");
  const [payment, setPayment] = useState<PaymentMode>("CASH");
  const [saleDate, setSaleDate] = useState(todayIso());
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [done, setDone] = useState<OfflineSale | null>(null);
  const [withGst, setWithGst] = useState(false);
  const [account, setAccount] = useState<Party | null>(null);
  const [paidNow, setPaidNow] = useState("");
  const [gstin, setGstin] = useState("");
  const [pos, setPos] = useState("");
  const [receiptPaymentDetails, setReceiptPaymentDetails] = useState<"NONE" | "UPI" | "BANK" | "BOTH">("NONE");
  const settings = useShopSettings();

  const addItem = (item: Inventory) => {
    setError(null);
    setLines((ls) => {
      const existing = ls.findIndex((l) => l.item.variantId === item.variantId);
      if (existing >= 0) {
        return ls.map((l, i) => (i === existing ? { ...l, qty: String((toNum(l.qty) || 0) + 1) } : l));
      }
      return [...ls, { item, qty: "1", price: defaultRate(item, withGst), priceEdited: false }];
    });
  };
  const update = (i: number, patch: Partial<Line>) => setLines((ls) => ls.map((l, j) => (j === i ? { ...l, ...patch } : l)));
  const remove = (i: number) => setLines((ls) => ls.filter((_, j) => j !== i));
  const toggleGst = (on: boolean) => {
    setWithGst(on);
    setLines((ls) => ls.map((l) => (l.priceEdited ? l : { ...l, price: defaultRate(l.item, on) })));
  };

  const totals = useMemo(() => {
    let total = 0;
    let gst = 0;
    let units = 0;
    for (const l of lines) {
      const q = toNum(l.qty);
      const p = toNum(l.price);
      if (!Number.isFinite(q) || !Number.isFinite(p)) continue;
      const lineTotal = q * p;
      const rate = withGst ? (l.item.gstPercentage ?? 18) : 0;
      total += lineTotal;
      gst += lineTotal - lineTotal / (1 + rate / 100);
      units += q;
    }
    return { total, gst, taxable: total - gst, units };
  }, [lines, withGst]);

  const problems = lines
    .map((l) => {
      const q = toNum(l.qty);
      const p = toNum(l.price);
      if (!Number.isInteger(q) || q < 1) return `${l.item.sku}: quantity must be a whole number, 1 or more`;
      if (q > l.item.availableQuantity) return `${l.item.sku}: only ${l.item.availableQuantity} in stock`;
      if (!Number.isFinite(p) || p < 0) return `${l.item.sku}: enter a price`;
      return null;
    })
    .filter(Boolean) as string[];
  if (payment === "CREDIT" && !account) problems.unshift("Choose the customer's account for a credit (udhaar) bill");
  if (payment === "CREDIT" && paidNow.trim() && (!Number.isFinite(Number(paidNow)) || Number(paidNow) < 0 || Number(paidNow) > totals.total + 0.001)) problems.unshift("'Paid now' must be between 0 and the bill total");
  if (withGst && gstin.trim() && !GSTIN_PATTERN.test(gstin.trim().toUpperCase())) problems.unshift("Customer GSTIN should be 15 characters");

  const save = useMutation({
    mutationFn: () =>
      shopApi.createBill({
        customerName: customerName.trim() || undefined,
        customerPhone: customerPhone.trim() || undefined,
        customerId: account?.id,
        customerGstin: withGst ? gstin.trim().toUpperCase() || undefined : undefined,
        placeOfSupply: withGst ? pos || undefined : undefined,
        withGst,
        amountPaid: payment === "CREDIT" && paidNow.trim() ? Number(paidNow) : undefined,
        paymentMode: payment,
        saleDate: saleDate !== todayIso() ? saleDate : undefined,
        note: note.trim() || undefined,
        items: lines.map((l) => ({ variantId: l.item.variantId, quantity: toNum(l.qty), pricePerUnit: Math.round(toNum(l.price) * 100) / 100 })),
      }),
    onSuccess: (bill) => {
      setDone(bill);
      setLines([]);
      setCustomerName("");
      setCustomerPhone("");
      setNote("");
      setPayment("CASH");
      setSaleDate(todayIso());
      setAccount(null);
      setPaidNow("");
      setGstin("");
      setPos("");
      setWithGst(false);
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      toast.success(`Bill ${bill.billNumber} saved`);
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    if (lines.length === 0) return setError("Add at least one item");
    if (payment === "CREDIT" && account?.creditLimit != null && account.balance + totals.total - (Number(paidNow) || 0) > account.creditLimit
      && !window.confirm(`${account.name} will go above their credit limit of ${formatPrice(account.creditLimit)}. Save anyway?`)) return;
    if (problems.length) return setError(problems[0]);
    setError(null);
    save.mutate();
  };

  return (
    <>
      <AdminPageHeader
        title="Counter billing"
        description="Bill a walk-in customer. Stock is reduced immediately and the sale appears in today's reports as a shop sale."
        crumbs={[{ href: "/admin/pos", label: "Counter billing" }]}
        actions={
          <Link href="/admin/sales" className="inline-flex h-9 items-center gap-1.5 rounded-lg border border-line bg-white px-3 text-sm font-medium text-ink hover:bg-surface">
            <ReceiptText className="size-4" aria-hidden /> All bills
          </Link>
        }
      />

      <div className="grid gap-6 lg:grid-cols-[1fr_22rem]">
        <section className="space-y-4">
          <VariantPicker onPick={addItem} autoFocus showFilters placeholder="Search product, company, size or SKU…" />

          <div className="overflow-x-auto rounded-xl border border-line bg-white">
            <table className="w-full min-w-[40rem] text-sm">
              <thead className="border-b border-line bg-surface text-left text-xs tracking-wider text-subtle uppercase">
                <tr>
                  <th className="px-4 py-3 font-semibold">Item</th>
                  <th className="px-2 py-3 font-semibold">Qty</th>
                  <th className="px-2 py-3 font-semibold">{withGst ? "Rate (incl. GST)" : "Rate"}</th>
                  <th className="px-4 py-3 text-right font-semibold">Amount</th>
                  <th className="w-10" />
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {lines.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="px-4 py-12 text-center text-sm text-subtle">
                      Search above and press Enter to add items to the bill.
                    </td>
                  </tr>
                ) : (
                  lines.map((l, i) => {
                    const q = toNum(l.qty);
                    const over = Number.isFinite(q) && q > l.item.availableQuantity;
                    const amount = (toNum(l.qty) || 0) * (toNum(l.price) || 0);
                    return (
                      <tr key={l.item.variantId}>
                        <td className="px-4 py-3">
                          <p className="font-medium text-ink">{itemTitle(l.item)}</p>
                          <p className={cn("text-xs", over ? "font-semibold text-error" : "text-subtle")}>
                            {[l.item.brandName, l.item.sku].filter(Boolean).join(" · ")} · {l.item.availableQuantity} in stock
                          </p>
                        </td>
                        <td className="px-2 py-3">
                          <div className="flex items-center gap-1">
                            <Button type="button" variant="outline" size="icon-sm" aria-label="Decrease quantity" onClick={() => update(i, { qty: String(Math.max(1, (toNum(l.qty) || 1) - 1)) })}>
                              <Minus aria-hidden />
                            </Button>
                            <Input aria-label={`Quantity for ${l.item.sku}`} inputMode="numeric" value={l.qty} onChange={(e) => update(i, { qty: e.target.value })} className={cn("h-8 w-16 text-center", over && "border-error")} aria-invalid={over} />
                            <Button type="button" variant="outline" size="icon-sm" aria-label="Increase quantity" onClick={() => update(i, { qty: String((toNum(l.qty) || 0) + 1) })}>
                              <Plus aria-hidden />
                            </Button>
                          </div>
                        </td>
                        <td className="px-2 py-3">
                          <Input aria-label={`Rate for ${l.item.sku}`} inputMode="decimal" value={l.price} onChange={(e) => update(i, { price: e.target.value, priceEdited: true })} className="h-8 w-28" />
                        </td>
                        <td className="px-4 py-3 text-right font-semibold tabular-nums">{formatPrice(amount)}</td>
                        <td className="pr-3">
                          <Button type="button" variant="ghost" size="icon-sm" aria-label={`Remove ${l.item.sku}`} onClick={() => remove(i)}>
                            <Trash2 aria-hidden />
                          </Button>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </section>

        <aside className="h-fit space-y-4 rounded-xl border border-line bg-white p-5 lg:sticky lg:top-6">
          <h2 className="text-base font-bold text-navy">Bill</h2>
          <Field id="cust-account" label="Customer account (optional; needed for udhaar)">
            <PartyPicker kind="CUSTOMER" label="Customer account" value={account} onChange={(p) => { setAccount(p); setGstin(""); setPos(""); }} />
          </Field>
          {!account && (
          <div className="grid grid-cols-2 gap-3">
            <Field id="cust-name" label="Customer (optional)">
              <Input id="cust-name" value={customerName} maxLength={120} onChange={(e) => setCustomerName(e.target.value)} className="h-9" />
            </Field>
            <Field id="cust-phone" label="Phone (optional)">
              <Input id="cust-phone" inputMode="tel" value={customerPhone} maxLength={20} onChange={(e) => setCustomerPhone(e.target.value)} className="h-9" />
            </Field>
          </div>
          )}
          <label className={cn("flex cursor-pointer items-start gap-2.5 rounded-lg border px-3 py-2.5 text-sm", withGst ? "border-navy bg-navy/[0.04]" : "border-line")}>
            <input type="checkbox" className="mt-0.5 size-4 accent-[#102f59]" checked={withGst} onChange={(e) => toggleGst(e.target.checked)} />
            <span>
              <span className="font-semibold text-ink">GST bill</span>
              <span className="block text-xs text-subtle">
                {withGst ? "Tax invoice with GST (INV series). Rates include GST." : "Off: plain bill without GST (BILL series)."}
              </span>
            </span>
          </label>
          {withGst && (
          <details className="rounded-lg border border-line px-3 py-2 text-sm" open={Boolean(gstin || pos)}>
            <summary className="cursor-pointer font-medium text-ink">GST invoice details (B2B)</summary>
            <div className="mt-2 grid grid-cols-2 gap-3">
              <Field id="cust-gstin" label="Customer GSTIN" hint={account?.gstin ? `Account: ${account.gstin}` : undefined}>
                <Input id="cust-gstin" value={gstin} maxLength={15} onChange={(e) => setGstin(e.target.value.toUpperCase())} className="h-9 font-mono" placeholder={account?.gstin ?? ""} />
              </Field>
              <Field id="cust-pos" label="Place of supply" hint={`Default: ${account?.stateCode ?? (gstin.slice(0, 2) || settings.data?.stateCode || "shop state")}`}>
                <NativeSelect id="cust-pos" value={pos} onChange={(e) => setPos(e.target.value)}>
                  <option value="">Auto</option>
                  {GST_STATES.map((s) => <option key={s.code} value={s.code}>{s.code} · {s.name}</option>)}
                </NativeSelect>
              </Field>
            </div>
          </details>
          )}
          <fieldset>
            <legend className="mb-1.5 text-sm font-medium text-ink">Payment</legend>
            <div className="flex flex-wrap gap-1.5">
              {PAYMENT_MODES.map((m) => (
                <button
                  key={m.value}
                  type="button"
                  aria-pressed={payment === m.value}
                  onClick={() => setPayment(m.value)}
                  className={cn("h-8 rounded-full border px-3 text-xs font-semibold", payment === m.value ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}
                >
                  {m.label}
                </button>
              ))}
            </div>
          </fieldset>
          <Field id="receipt-payment-details" label="Payment details on printed receipt" hint="Keep private by default; choose only what this customer needs.">
            <NativeSelect id="receipt-payment-details" value={receiptPaymentDetails} onChange={(e) => setReceiptPaymentDetails(e.target.value as "NONE" | "UPI" | "BANK" | "BOTH")}>
              <option value="NONE">Do not print payment details</option>
              <option value="UPI">UPI ID only</option>
              <option value="BANK">Bank details only</option>
              <option value="BOTH">Bank details and UPI ID</option>
            </NativeSelect>
          </Field>
          {payment === "CREDIT" && (
            <Field id="paid-now" label="Paid now (optional)" hint={`The rest (${formatPrice(Math.max(0, totals.total - (Number(paidNow) || 0)))}) goes on ${account?.name ?? "the customer"}'s account`}>
              <Input id="paid-now" inputMode="decimal" value={paidNow} onChange={(e) => setPaidNow(e.target.value)} className="h-9" placeholder="0" />
            </Field>
          )}
          <div className="grid grid-cols-2 gap-3">
            <Field id="bill-date" label="Date" hint="Change only for an earlier day's bill">
              <Input id="bill-date" type="date" value={saleDate} max={todayIso()} onChange={(e) => setSaleDate(e.target.value || todayIso())} className="h-9" />
            </Field>
            <Field id="bill-note" label="Note">
              <Input id="bill-note" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} className="h-9" />
            </Field>
          </div>

          <dl className="space-y-1.5 border-t border-line pt-4 text-sm">
            <div className="flex justify-between text-subtle"><dt>Items</dt><dd className="tabular-nums">{totals.units}</dd></div>
            {withGst && (
              <>
                <div className="flex justify-between text-subtle"><dt>Taxable value</dt><dd className="tabular-nums">{formatPrice(totals.taxable)}</dd></div>
                <div className="flex justify-between text-subtle"><dt>GST (included)</dt><dd className="tabular-nums">{formatPrice(totals.gst)}</dd></div>
              </>
            )}
            <div className="flex justify-between pt-1 text-lg font-extrabold text-navy"><dt>Total</dt><dd className="tabular-nums">{formatPrice(totals.total)}</dd></div>
          </dl>

          {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error">{error}</p>}
          <Button type="button" variant="cta" size="xl" className="w-full" disabled={save.isPending || lines.length === 0} onClick={submit}>
            {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save bill
          </Button>
        </aside>
      </div>

      {done && (
        <Dialog open onOpenChange={(o) => !o && setDone(null)}>
          <DialogContent className="sm:max-w-sm">
            <DialogHeader>
              <DialogTitle className="flex items-center gap-2 font-heading text-navy">
                <CheckCircle2 className="size-5 text-success" aria-hidden /> Bill saved
              </DialogTitle>
              <DialogDescription>
                {done.billNumber} · {done.itemCount} item{done.itemCount === 1 ? "" : "s"} · <strong className="text-ink">{formatPrice(done.totalAmount)}</strong>
              </DialogDescription>
            </DialogHeader>
            <div className="flex justify-end gap-2">
              <Button variant="outline" onClick={() => { setDone(null); setReceiptPaymentDetails("NONE"); }}>New bill</Button>
              <Button onClick={() => {
                const receiptSettings = !settings.data || receiptPaymentDetails === "BOTH"
                  ? settings.data
                  : {
                    ...settings.data,
                    bankName: receiptPaymentDetails === "UPI" || receiptPaymentDetails === "NONE" ? null : settings.data.bankName,
                    bankAccountNumber: receiptPaymentDetails === "UPI" || receiptPaymentDetails === "NONE" ? null : settings.data.bankAccountNumber,
                    bankIfsc: receiptPaymentDetails === "UPI" || receiptPaymentDetails === "NONE" ? null : settings.data.bankIfsc,
                    upiId: receiptPaymentDetails === "BANK" || receiptPaymentDetails === "NONE" ? null : settings.data.upiId,
                  };
                if (!printBill(done, receiptSettings)) toast.error("Allow pop-ups to print the bill");
              }}>
                <Printer aria-hidden /> Print
              </Button>
            </div>
          </DialogContent>
        </Dialog>
      )}
    </>
  );
}
