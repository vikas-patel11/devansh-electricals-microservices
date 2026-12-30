"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { paymentApi, shopApi } from "@/lib/api/endpoints";
import { todayIso } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import type { DailyCashSummary } from "@/types/daily-cash";

const sum = (values: number[]) => values.reduce((total, value) => total + Math.round(value * 100), 0) / 100;
const amount = (values: Record<string, number>, mode: string) => values[mode] ?? 0;
const errorMessage = (error: Error) => error.message || "Could not save. Please try again.";

function Card({ title, value, detail }: { title: string; value: string; detail: string }) {
  return <div className="rounded-xl border border-line bg-white p-4"><p className="text-xs text-subtle">{title}</p><p className="mt-1 text-xl font-bold text-navy tabular-nums">{value}</p><p className="mt-1 text-xs text-subtle">{detail}</p></div>;
}

function CashEditor({ date, data }: { date: string; data: DailyCashSummary }) {
  const qc = useQueryClient();
  const [opening, setOpening] = useState(data.day ? String(data.day.openingCash) : data.suggestedOpening == null ? "" : String(data.suggestedOpening));
  const [counted, setCounted] = useState(data.day?.countedCash == null ? "" : String(data.day.countedCash));
  const [note, setNote] = useState(data.day?.note ?? "");
  const [direction, setDirection] = useState<"IN" | "OUT">("OUT");
  const [movementAmount, setMovementAmount] = useState("");
  const [reason, setReason] = useState("");
  const [voidId, setVoidId] = useState<number | null>(null);
  const [voidReason, setVoidReason] = useState("");
  const refresh = () => qc.invalidateQueries({ queryKey: ["admin", "shop", "daily-cash", date] });
  const save = useMutation({
    mutationFn: () => shopApi.saveCashDay(date, { openingCash: Number(opening), countedCash: counted === "" ? null : Number(counted), note: note.trim(), version: data.day?.version ?? null }),
    onSuccess: () => { toast.success("Cash count saved"); refresh(); },
    onError: (error) => toast.error(errorMessage(error)),
  });
  const add = useMutation({
    mutationFn: () => shopApi.addCashMovement(date, { direction, amount: Number(movementAmount), reason: reason.trim() }),
    onSuccess: () => { setMovementAmount(""); setReason(""); toast.success("Cash movement saved"); refresh(); },
    onError: (error) => toast.error(errorMessage(error)),
  });
  const cancel = useMutation({
    mutationFn: (id: number) => shopApi.voidCashMovement(date, id, voidReason.trim()),
    onSuccess: () => { setVoidId(null); setVoidReason(""); toast.success("Cash movement voided"); refresh(); },
    onError: (error) => toast.error(errorMessage(error)),
  });
  const cashBills = amount(data.counterReceipts, "CASH");
  const cashAccount = amount(data.accountReceipts, "CASH");
  const cashRefunds = amount(data.refunds, "CASH");

  return (
    <div className="space-y-5">
      <section className="rounded-xl border border-line bg-white p-5">
        <h2 className="font-bold text-navy">Cash drawer / cash in hand</h2>
        <p className="mt-1 text-sm text-subtle">Expected = opening + cash bills + khata cash received − cash refunds − supplier cash payments + other cash in − other cash out.</p>
        <div className="mt-4 grid grid-cols-2 gap-3 md:grid-cols-4">
          <Card title="Opening" value={formatPrice(data.day?.openingCash)} detail={data.day ? "Saved opening cash" : "Enter and save opening cash"} />
          <Card title="Expected cash" value={formatPrice(data.expectedCash)} detail={data.unknownPaymentCount ? "Unavailable: payment mode or amount is missing" : "Based on recorded cash movements"} />
          <Card title="Counted cash" value={formatPrice(data.day?.countedCash)} detail="Money physically counted" />
          <Card title="Difference" value={formatPrice(data.difference)} detail="Counted minus expected" />
        </div>
        <p className="mt-3 text-xs text-subtle">Cash bills {formatPrice(cashBills)} + khata {formatPrice(cashAccount)} − refunds {formatPrice(cashRefunds)} − suppliers {formatPrice(data.supplierCashPaid)} + other in {formatPrice(data.manualCashIn)} − other out {formatPrice(data.manualCashOut)}</p>
        <form className="mt-5 grid gap-3 md:grid-cols-2" onSubmit={(e) => { e.preventDefault(); save.mutate(); }}>
          <Field id="opening-cash" label="Opening cash" hint={data.day ? "Saved amount; edit only if correcting it." : data.suggestedOpening == null ? "No previous-day closing saved. Enter the actual opening cash." : "Suggested from the previous day’s counted closing; confirm it."}>
            <Input id="opening-cash" type="number" inputMode="decimal" min="0" max="999999999999.99" step="0.01" value={opening} onChange={(e) => setOpening(e.target.value)} required />
          </Field>
          <Field id="counted-cash" label="Counted closing cash" hint="Leave blank until cash is counted.">
            <Input id="counted-cash" type="number" inputMode="decimal" min="0" max="999999999999.99" step="0.01" value={counted} onChange={(e) => setCounted(e.target.value)} />
          </Field>
          <Field id="cash-note" label="Difference / daily note" className="md:col-span-2">
            <Textarea id="cash-note" maxLength={1000} value={note} onChange={(e) => setNote(e.target.value)} placeholder="Explain any difference or add a note" />
          </Field>
          <div className="md:col-span-2"><Button type="submit" disabled={save.isPending}>Save cash count</Button></div>
        </form>
      </section>

      <section className="rounded-xl border border-line bg-white p-5">
        <h2 className="font-bold text-navy">Other cash in / out</h2>
        <p className="mt-1 text-sm text-subtle">Record only cash not already entered in a bill, khata, supplier payment or return—for example, an expense or cash deposited in the bank.</p>
        <form className="mt-4 grid items-end gap-3 md:grid-cols-[10rem_12rem_1fr_auto]" onSubmit={(e) => { e.preventDefault(); add.mutate(); }}>
          <Field id="cash-direction" label="Type"><NativeSelect id="cash-direction" value={direction} onChange={(e) => setDirection(e.target.value === "IN" ? "IN" : "OUT")}><option value="IN">Cash in</option><option value="OUT">Cash out</option></NativeSelect></Field>
          <Field id="cash-amount" label="Amount"><Input id="cash-amount" type="number" inputMode="decimal" min="0.01" max="999999999999.99" step="0.01" value={movementAmount} onChange={(e) => setMovementAmount(e.target.value)} required /></Field>
          <Field id="cash-reason" label="Reason"><Input id="cash-reason" maxLength={255} value={reason} onChange={(e) => setReason(e.target.value)} required /></Field>
          <Button type="submit" disabled={!data.day || add.isPending || !reason.trim()}>Add entry</Button>
        </form>
        {!data.day && <p className="mt-2 text-xs text-subtle">Save opening cash first.</p>}
        <ul className="mt-4 divide-y divide-line">
          {data.movements.map((m) => (
            <li key={m.id} className="py-3 text-sm">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className={m.voidedAt ? "text-subtle line-through" : ""}><b>{m.direction === "IN" ? "In" : "Out"} · {formatPrice(m.amount)}</b> — {m.reason}</span>
                {m.voidedAt ? <span className="text-xs text-subtle">Voided: {m.voidReason}</span> : <Button type="button" size="sm" variant="ghost" onClick={() => { setVoidId(m.id); setVoidReason(""); }}>Void</Button>}
              </div>
              {voidId === m.id && !m.voidedAt && <form className="mt-2 flex flex-wrap gap-2" onSubmit={(e) => { e.preventDefault(); cancel.mutate(m.id); }}><label htmlFor={`void-${m.id}`} className="sr-only">Reason for voiding</label><Input id={`void-${m.id}`} className="max-w-sm" placeholder="Reason for voiding" maxLength={255} value={voidReason} onChange={(e) => setVoidReason(e.target.value)} required /><Button type="submit" variant="destructive" size="sm" disabled={cancel.isPending || !voidReason.trim()}>Confirm void</Button><Button type="button" variant="outline" size="sm" onClick={() => setVoidId(null)}>Cancel</Button></form>}
            </li>
          ))}
          {!data.movements.length && <li className="py-3 text-sm text-subtle">No other cash entries for this day.</li>}
        </ul>
      </section>
    </div>
  );
}

function DailyCash() {
  const [date, setDate] = useState(todayIso());
  const cash = useQuery({ queryKey: ["admin", "shop", "daily-cash", date], queryFn: () => shopApi.dailyCash(date) });
  const online = useQuery({ queryKey: ["admin", "payments", "daily", date], queryFn: () => paymentApi.daily(date) });
  const accounts = useQuery({ queryKey: ["admin", "shop", "accounts-summary"], queryFn: shopApi.accountsSummary });
  const data = cash.data;
  const counterTotal = data ? sum([...Object.values(data.counterReceipts), ...Object.values(data.accountReceipts)]) : null;
  const refunds = data ? sum(Object.values(data.refunds)) : null;
  const received = data && online.data && !data.unknownPaymentCount && !online.data.missingCaptureHistory
    ? sum([counterTotal ?? 0, online.data.captured, -(refunds ?? 0), -online.data.refunded]) : null;

  return (
    <>
      <AdminPageHeader title="Daily cash & sales" description="Daily sales, payments received and cash-in-hand reconciliation." crumbs={[{ href: "/admin/daily-cash", label: "Daily cash & sales" }]} />
      <Field id="cash-date" label="Business date" className="mb-5 w-48"><Input id="cash-date" type="date" max={todayIso()} value={date} onChange={(e) => { if (e.target.value) setDate(e.target.value); }} /></Field>
      {cash.isLoading ? <p>Loading daily figures…</p> : cash.isError || !data ? (
        <ErrorState title="Could not load daily figures" action={<Button onClick={() => cash.refetch()}>Retry</Button>} />
      ) : (
        <div className="space-y-5">
          <section className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <Card title="Online sales" value={formatPrice(data.onlineSales)} detail="Net sales recorded on this day" />
            <Card title="Counter sales" value={formatPrice(data.counterSales)} detail="Net sales after returns and cancellations" />
            <Card title="Credit billed" value={data.unknownPaymentCount ? "Incomplete" : formatPrice(data.creditBilled)} detail="Credit originally given on bills; before later returns or payments" />
            <Card title="Khata due now" value={accounts.isError ? "Unavailable" : formatPrice(accounts.data?.receivable)} detail="Current total across customers, not limited to this day" />
          </section>
          <section className="rounded-xl border border-line bg-white p-5">
            <h2 className="font-bold text-navy">Payments received</h2>
            <p className="mt-1 text-sm text-subtle">Receipts are counted on their recorded payment day. Sales and received money may differ.</p>
            <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
              {(["CASH", "UPI", "CARD", "BANK_TRANSFER"] as const).map((mode) => (
                <Card key={mode} title={mode === "BANK_TRANSFER" ? "Bank" : mode === "CASH" ? "Cash received" : `${mode} received`} value={data.unknownPaymentCount ? "Incomplete" : formatPrice(sum([amount(data.counterReceipts, mode), amount(data.accountReceipts, mode)]))} detail="Counter bills + khata payments" />
              ))}
              <Card title="Website orders paid" value={online.isError ? "Unavailable" : online.data?.missingCaptureHistory ? "Incomplete" : formatPrice(online.data?.captured)} detail="Confirmed UPI, cash-on-delivery and gateway payments; not bank settlement" />
              <Card title="Refunds paid" value={online.isError || online.data?.missingCaptureHistory || data.unknownPaymentCount ? "Incomplete" : online.data ? formatPrice(sum([refunds ?? 0, online.data.refunded])) : "…"} detail="Counter refunds + successful online refunds" />
              <Card title="Net received" value={received === null ? "Incomplete" : formatPrice(received)} detail="All recorded receipts minus refunds; excludes test payments" />
            </div>
            {data.unknownPaymentCount > 0 && <p role="alert" className="mt-3 text-sm text-error">{data.unknownPaymentCount} older payment record(s) lack an amount or mode. Cash and receipt totals are incomplete.</p>}
            {online.isError && <p role="alert" className="mt-3 text-sm text-error">Online payments could not be loaded. <button className="underline" onClick={() => online.refetch()}>Retry</button></p>}
            {online.data && <p className="mt-3 text-xs text-subtle">Online dates are converted to India time, assuming earlier timestamps used the payment server&apos;s current timezone ({online.data.timestampZone}). Pending refunds are not counted. Test/mock captures {formatPrice(online.data.mockCaptured)} and refunds {formatPrice(online.data.mockRefunded)} are excluded.{online.data.missingCaptureHistory > 0 && ` ${online.data.missingCaptureHistory} payment(s) lack capture history; online totals are incomplete.`}</p>}
            <p className="mt-2 text-xs text-subtle">The paid-now amount on a credit bill is recorded as cash. Voiding a bill does not itself record a refund; record actual money returned separately. Bank settlement and unrecorded transactions are not included.</p>
          </section>
          <CashEditor key={`${date}-${data.day?.version ?? "new"}`} date={date} data={data} />
          <p className="text-xs text-subtle">Earlier dates can change if a sale, payment or return is entered or corrected later. <Link href="/admin/sales" className="text-navy underline">View sales</Link> · <Link href="/admin/khata" className="text-navy underline">View khata</Link></p>
        </div>
      )}
    </>
  );
}

export default function DailyCashPage() {
  return <RequireRole roles={["ADMIN"]}><DailyCash /></RequireRole>;
}
