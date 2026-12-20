"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Ban, Eye, Loader2, Plus, Printer, ReceiptText, Search, Undo2 } from "lucide-react";
import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { Suspense, useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { printChallan, type ChallanCopy } from "@/components/admin/shop/challan-print";
import { useShopSettings } from "@/components/admin/shop/use-shop-settings";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button, buttonVariants } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useSession } from "@/hooks/use-session";
import { challanApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { addDays, formatDay, todayIso } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { stateName } from "@/lib/utils/gst";
import type { PaymentMode } from "@/types/api";
import { CHALLAN_STATUS, PURPOSES, type Challan, type ChallanDirection } from "@/types/challan";

const fmtQty = (n: number) => (Number.isInteger(n) ? String(n) : String(Number(n.toFixed(3))));

function Pill<T extends string>({ value, current, onClick, children }: { value: T; current: T; onClick: (v: T) => void; children: React.ReactNode }) {
  return (
    <button type="button" aria-pressed={value === current} onClick={() => onClick(value)}
      className={cn("h-8 rounded-full border px-3 text-xs font-semibold", value === current ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}>
      {children}
    </button>
  );
}

function ReturnForm({ c, onDone }: { c: Challan; onDone: () => void }) {
  const qc = useQueryClient();
  const out = (c.lines ?? []).filter((l) => l.quantity - l.returnedQuantity > 0);
  const [qty, setQty] = useState<Record<number, string>>({});
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: () => challanApi.recordReturn(c.id, {
      items: out.filter((l) => Number(qty[l.id] || 0) > 0).map((l) => ({ lineId: l.id, quantity: Number(qty[l.id]) })),
      note: note.trim() || undefined,
    }),
    onSuccess: (x) => {
      qc.setQueryData(["admin", "shop", "challan", c.id], x);
      qc.invalidateQueries({ queryKey: ["admin", "shop", "challans"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success("Return recorded");
      onDone();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  return (
    <form className="space-y-3 rounded-lg border border-amber-200 bg-amber-50/40 p-3" onSubmit={(e) => {
      e.preventDefault();
      const chosen = out.filter((l) => Number(qty[l.id] || 0) > 0);
      if (!chosen.length) return setError("Enter what came back");
      const bad = chosen.find((l) => Number(qty[l.id]) > l.quantity - l.returnedQuantity || (l.variantId != null && !Number.isInteger(Number(qty[l.id]))));
      if (bad) return setError(`${bad.description}: at most ${fmtQty(bad.quantity - bad.returnedQuantity)} (whole numbers for stocked items)`);
      setError(null);
      save.mutate();
    }}>
      <p className="text-sm font-semibold">What came back?</p>
      <AdminTable head={["Item", "Sent", "Still out", "Came back"]} minWidth="30rem">
        {out.map((l) => (
          <tr key={l.id}>
            <Td className="font-medium">{l.description}</Td>
            <Td className="tabular-nums">{fmtQty(l.quantity)} {l.unit}</Td>
            <Td className="tabular-nums">{fmtQty(l.quantity - l.returnedQuantity)}</Td>
            <Td><Input aria-label={`Returned quantity of ${l.description}`} inputMode="decimal" placeholder="0" value={qty[l.id] ?? ""} onChange={(e) => setQty((m) => ({ ...m, [l.id]: e.target.value }))} className="h-8 w-20 bg-white" /></Td>
          </tr>
        ))}
      </AdminTable>
      <Field id="ret-note" label="Note (optional)"><Input id="ret-note" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} className="h-9 bg-white" /></Field>
      {error && <p role="alert" className="text-sm font-medium text-error">{error}</p>}
      <div className="flex justify-end gap-2">
        <Button type="button" variant="outline" onClick={onDone}>Cancel</Button>
        <Button type="submit" disabled={save.isPending}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save</Button>
      </div>
    </form>
  );
}

const PAY: { value: PaymentMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "CARD", label: "Card" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CREDIT", label: "Credit (udhaar)" },
];

function BillForm({ c, onDone }: { c: Challan; onDone: () => void }) {
  const qc = useQueryClient();
  const [mode, setMode] = useState<PaymentMode>(c.partyType === "CUSTOMER" ? "CREDIT" : "CASH");
  const [paid, setPaid] = useState("");
  const [withGst, setWithGst] = useState(c.withGst);
  const [error, setError] = useState<string | null>(null);
  const creditBlocked = mode === "CREDIT" && !(c.partyType === "CUSTOMER" && c.partyId);
  const save = useMutation({
    mutationFn: () => challanApi.convertToBill(c.id, { paymentMode: mode, amountPaid: mode === "CREDIT" && paid.trim() ? Number(paid) : undefined, withGst }),
    onSuccess: (bill) => {
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success(`Bill ${bill.billNumber} created`);
      onDone();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  return (
    <form className="space-y-3 rounded-lg border border-line bg-surface/60 p-3" onSubmit={(e) => { e.preventDefault(); if (creditBlocked) return setError("Credit needs the challan to be on a customer account"); setError(null); save.mutate(); }}>
      <p className="text-sm font-semibold">Bill the goods still with {c.partyName}</p>
      <div className="flex flex-wrap gap-1.5">{PAY.map((p) => <Pill key={p.value} value={p.value} current={mode} onClick={setMode}>{p.label}</Pill>)}</div>
      {mode === "CREDIT" && <Field id="bill-paid" label="Paid now (optional)"><Input id="bill-paid" inputMode="decimal" value={paid} onChange={(e) => setPaid(e.target.value)} className="h-9 w-40 bg-white" placeholder="0" /></Field>}
      <label className="flex items-center gap-2 text-sm"><input type="checkbox" checked={withGst} onChange={(e) => setWithGst(e.target.checked)} /> GST bill</label>
      {creditBlocked && <p className="text-xs text-amber-700">This challan isn&apos;t on a customer account, so credit isn&apos;t available.</p>}
      {error && <p role="alert" className="text-sm font-medium text-error">{error}</p>}
      <div className="flex justify-end gap-2">
        <Button type="button" variant="outline" onClick={onDone}>Cancel</Button>
        <Button type="submit" disabled={save.isPending}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Create bill</Button>
      </div>
    </form>
  );
}

function ChallanDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const qc = useQueryClient();
  const { isAdmin } = useSession();
  const settings = useShopSettings();
  const q = useQuery({ queryKey: ["admin", "shop", "challan", id], queryFn: () => challanApi.get(id) });
  const [mode, setMode] = useState<"view" | "return" | "bill" | "cancel">("view");
  const [copies, setCopies] = useState<ChallanCopy[]>(["ORIGINAL", "DUPLICATE"]);
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const cancel = useMutation({
    mutationFn: () => challanApi.cancel(id, reason.trim()),
    onSuccess: (x) => {
      qc.setQueryData(["admin", "shop", "challan", id], x);
      qc.invalidateQueries({ queryKey: ["admin", "shop", "challans"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success("Challan cancelled");
      setMode("view");
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  const c = q.data;
  const open = c && (c.status === "ISSUED" || c.status === "PARTIALLY_RETURNED");
  const canReturn = c && open && c.direction === "OUTWARD" && c.returnable;
  const canBill = c && open && c.direction === "OUTWARD";
  const toggleCopy = (cp: ChallanCopy) => setCopies((xs) => (xs.includes(cp) ? xs.filter((x) => x !== cp) : [...xs, cp]));

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[92vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="flex flex-wrap items-center gap-2 font-heading text-navy">
            {c?.challanNumber ?? "Challan"} {c && <StatusBadge label={CHALLAN_STATUS[c.status].label} tone={CHALLAN_STATUS[c.status].tone} />}
          </DialogTitle>
          <DialogDescription>
            {c ? `${formatDay(c.challanDate, true)} · ${c.direction === "OUTWARD" ? "Sent to" : "Received from"} ${c.partyName} · ${PURPOSES[c.purpose].label}` : "Loading…"}
          </DialogDescription>
        </DialogHeader>
        {c && (
          <>
            <div className="grid gap-2 rounded-lg bg-surface p-3 text-sm sm:grid-cols-2">
              <p>{[c.partyAddress, c.partyPhone, c.partyGstin && `GSTIN ${c.partyGstin}`, c.partyStateCode && stateName(c.partyStateCode)].filter(Boolean).join(" · ") || "—"}</p>
              <p className="text-subtle">
                {[c.referenceNumber && `Ref ${c.referenceNumber}`, c.vehicleNumber && `Vehicle ${c.vehicleNumber}`, c.transporterName, c.ewayBillNumber && `E-way ${c.ewayBillNumber}`].filter(Boolean).join(" · ") || "No transport details"}
              </p>
              <p className="text-xs text-subtle sm:col-span-2">
                {c.returnable ? `Returnable${c.expectedReturnDate ? ` by ${formatDay(c.expectedReturnDate, true)}` : ""}` : "Not returnable"} ·{" "}
                {c.affectsStock ? "Moves stock" : "No stock effect"} · {c.withGst ? "With GST" : "Without GST"}
                {c.billNumber && <> · Billed as <Link href={`/admin/sales?bill=${c.offlineSaleId}`} className="font-semibold text-navy hover:underline">{c.billNumber}</Link></>}
                {c.cancelReason && <> · Cancelled: {c.cancelReason}</>}
              </p>
            </div>
            <AdminTable head={["Item", "HSN", "Qty", "Back", "Rate", "Amount"]} minWidth="36rem">
              {(c.lines ?? []).map((l) => (
                <tr key={l.id}>
                  <Td><p className="font-medium">{l.description}</p>{l.sku && <p className="text-xs text-subtle">{l.sku}</p>}</Td>
                  <Td className="font-mono text-xs">{l.hsnCode ?? "—"}</Td>
                  <Td className="tabular-nums">{fmtQty(l.quantity)} {l.unit}</Td>
                  <Td className="tabular-nums text-subtle">{l.returnedQuantity > 0 ? fmtQty(l.returnedQuantity) : ""}</Td>
                  <Td className="tabular-nums">{formatPrice(l.rate)}</Td>
                  <Td className="tabular-nums">{formatPrice(l.amount)}</Td>
                </tr>
              ))}
            </AdminTable>
            <p className="text-right text-sm text-subtle">
              Qty {fmtQty(c.totalQuantity)} · {formatPrice(c.taxableAmount)}{c.withGst && <> + GST {formatPrice(c.gstAmount)}</>} = <strong className="text-navy">{formatPrice(c.totalAmount)}</strong>
            </p>
            {c.notes && <p className="rounded-lg border border-dashed border-line p-2 text-sm text-subtle">{c.notes}</p>}

            {mode === "return" ? (
              <ReturnForm c={c} onDone={() => setMode("view")} />
            ) : mode === "bill" ? (
              <BillForm c={c} onDone={() => { setMode("view"); q.refetch(); }} />
            ) : mode === "cancel" ? (
              <form className="space-y-3 rounded-lg border border-red-200 bg-red-50/50 p-3" onSubmit={(e) => { e.preventDefault(); if (!reason.trim()) return setError("Give a reason"); setError(null); cancel.mutate(); }}>
                <Field id="cancel-reason" label="Why cancel?" error={error ?? undefined} hint={c.affectsStock ? "Stock moved by this challan is put back." : undefined}>
                  <Input id="cancel-reason" value={reason} maxLength={255} onChange={(e) => setReason(e.target.value)} className="h-9 bg-white" autoFocus />
                </Field>
                <div className="flex justify-end gap-2">
                  <Button type="button" variant="outline" onClick={() => setMode("view")}>Keep</Button>
                  <Button type="submit" variant="destructive" disabled={cancel.isPending}>{cancel.isPending && <Loader2 className="animate-spin" aria-hidden />} Cancel challan</Button>
                </div>
              </form>
            ) : (
              <div className="space-y-3">
                <fieldset className="flex flex-wrap items-center gap-3 text-sm">
                  <legend className="sr-only">Copies to print</legend>
                  <span className="text-subtle">Print copies:</span>
                  {(["ORIGINAL", "DUPLICATE", "TRIPLICATE"] as ChallanCopy[]).map((cp) => (
                    <label key={cp} className="flex items-center gap-1.5"><input type="checkbox" checked={copies.includes(cp)} onChange={() => toggleCopy(cp)} /> {cp[0] + cp.slice(1).toLowerCase()}</label>
                  ))}
                </fieldset>
                <div className="flex flex-wrap justify-end gap-2">
                  {isAdmin && c.status !== "CANCELLED" && c.status !== "BILLED" && <Button variant="outline" onClick={() => setMode("cancel")}><Ban aria-hidden /> Cancel</Button>}
                  {canReturn && <Button variant="outline" onClick={() => setMode("return")}><Undo2 aria-hidden /> Goods came back</Button>}
                  {canBill && <Button variant="outline" onClick={() => setMode("bill")}><ReceiptText aria-hidden /> Convert to bill</Button>}
                  <Button disabled={copies.length === 0} onClick={() => { if (!printChallan(c, settings.data, copies)) toast.error("Allow pop-ups to print"); }}><Printer aria-hidden /> Print</Button>
                </div>
              </div>
            )}
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}

function ChallansInner() {
  const params = useSearchParams();
  const openParam = Number(params.get("open"));
  const [viewing, setViewing] = useState<number | null>(Number.isInteger(openParam) && openParam > 0 ? openParam : null);
  const [from, setFrom] = useState(addDays(todayIso(), -89));
  const [to, setTo] = useState(todayIso());
  const [direction, setDirection] = useState<"ALL" | ChallanDirection>("ALL");
  const [status, setStatus] = useState("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const list = useQuery({
    queryKey: ["admin", "shop", "challans", from, to, direction, status, search, page],
    queryFn: () => challanApi.list({ from, to, direction, status, search, page, size: 20 }),
    placeholderData: keepPreviousData,
  });

  return (
    <>
      <AdminPageHeader
        title="Delivery challans"
        description="Goods sent or received without a bill: supply billed later, sale on approval, repair, job work, stock transfer, demo, samples and returns to suppliers."
        crumbs={[{ href: "/admin/challans", label: "Challans" }]}
        actions={<Link href="/admin/challans/new" className={buttonVariants({ variant: "cta" })}><Plus aria-hidden /> New challan</Link>}
      />
      <div className="mb-3 flex flex-wrap items-end gap-3">
        <div className="flex flex-wrap gap-1.5" role="group" aria-label="Direction">
          <Pill value="ALL" current={direction} onClick={(v) => { setDirection(v); setPage(0); }}>All</Pill>
          <Pill value="OUTWARD" current={direction} onClick={(v) => { setDirection(v); setPage(0); }}>Sent out</Pill>
          <Pill value="INWARD" current={direction} onClick={(v) => { setDirection(v); setPage(0); }}>Received</Pill>
        </div>
        <div className="flex flex-wrap gap-1.5" role="group" aria-label="Status">
          {[["ALL", "Any status"], ["OPEN", "Open"], ["BILLED", "Billed"], ["RETURNED", "Returned"], ["CANCELLED", "Cancelled"]].map(([v, l]) => (
            <Pill key={v} value={v} current={status} onClick={(x) => { setStatus(x); setPage(0); }}>{l}</Pill>
          ))}
        </div>
      </div>
      <div className="mb-3 flex flex-wrap items-end gap-3">
        <Field id="cf" label="From"><Input id="cf" type="date" value={from} max={to} onChange={(e) => { setFrom(e.target.value); setPage(0); }} className="h-9 bg-white" /></Field>
        <Field id="ct" label="To"><Input id="ct" type="date" value={to} min={from} max={todayIso()} onChange={(e) => { setTo(e.target.value); setPage(0); }} className="h-9 bg-white" /></Field>
        <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
          <label htmlFor="csearch" className="sr-only">Search challans</label>
          <Input id="csearch" placeholder="Challan no., party, ref or vehicle" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-9 w-64 bg-white" />
          <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
        </form>
      </div>
      <AdminTable head={["Challan", "Date", "Type", "Party", "Purpose", "Qty", "Value", "Status", ""]} minWidth="60rem">
        {list.isLoading ? (
          <TableMessage colSpan={9}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={9}>Couldn&apos;t load challans.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={9}>No challans in this period.</TableMessage>
        ) : (
          list.data.content.map((c) => (
            <tr key={c.id} className={cn("hover:bg-surface/60", c.status === "CANCELLED" && "text-subtle")}>
              <Td className="font-mono text-xs">{c.challanNumber}</Td>
              <Td className="whitespace-nowrap">{formatDay(c.challanDate, true)}</Td>
              <Td>{c.direction === "OUTWARD" ? "Sent" : "Received"}</Td>
              <Td className="font-medium">{c.partyName}</Td>
              <Td>{PURPOSES[c.purpose].label}{c.returnable && <span className="ml-1 text-xs text-subtle">(returnable)</span>}</Td>
              <Td className="tabular-nums">{fmtQty(c.totalQuantity)}</Td>
              <Td className="tabular-nums">{c.totalAmount > 0 ? formatPrice(c.totalAmount) : "—"}</Td>
              <Td><StatusBadge label={CHALLAN_STATUS[c.status].label} tone={CHALLAN_STATUS[c.status].tone} /></Td>
              <Td className="text-right"><Button variant="ghost" size="sm" onClick={() => setViewing(c.id)}><Eye aria-hidden /> View</Button></Td>
            </tr>
          ))
        )}
      </AdminTable>
      <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} className="mt-4" />
      {viewing != null && <ChallanDetail id={viewing} onClose={() => setViewing(null)} />}
    </>
  );
}

export default function ChallansPage() {
  return (
    <Suspense>
      <ChallansInner />
    </Suspense>
  );
}
