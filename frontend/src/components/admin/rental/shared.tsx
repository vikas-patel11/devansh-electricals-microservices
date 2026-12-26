"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CalendarDays, Loader2 } from "lucide-react";
import { useRef, useState, useSyncExternalStore, type ReactNode } from "react";
import { toast } from "sonner";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { ApiClientError } from "@/lib/api/client";
import { rentalApi } from "@/lib/api/rental";
import { cn } from "@/lib/utils";
import { todayIso } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import { INVOICE_STATUS, LEASE_STATUS, PAYMENT_MODES, UNIT_STATUS, num } from "@/lib/utils/rental";
import type { InvoiceStatus, LeaseStatus, RentPaymentMode, UnitStatus } from "@/types/rental";

/** Every rental query key starts with this, so one invalidate refreshes all rental screens. */
export const RK = ["admin", "rentals"] as const;

const subscribeOrder = (notify: () => void) => {
  window.addEventListener("storage", notify);
  window.addEventListener("rental-order", notify);
  return () => { window.removeEventListener("storage", notify); window.removeEventListener("rental-order", notify); };
};

export function useRowOrder<T extends { id: number }>(key: string, rows: T[]) {
  const raw = useSyncExternalStore(subscribeOrder, () => {
    try { return localStorage.getItem(key) ?? "[]"; }
    catch (error) { console.error("Could not read saved rental row order", error); return "[]"; }
  }, () => "[]");
  let order: number[] = [];
  try {
    const parsed: unknown = JSON.parse(raw);
    if (Array.isArray(parsed)) order = parsed.filter((id): id is number => typeof id === "number");
  } catch (error) {
    console.error("Invalid saved rental row order", error);
  }
  const positions = new Map(order.map((id, index) => [id, index]));
  const sorted = [...rows].sort((a, b) => (positions.get(a.id) ?? Infinity) - (positions.get(b.id) ?? Infinity));
  const [dragging, setDragging] = useState<number | null>(null);
  const drop = (target: number) => {
    if (dragging === null || dragging === target) return;
    const all = [...order, ...rows.map((row) => row.id).filter((id) => !positions.has(id))];
    const from = all.indexOf(dragging);
    const to = all.indexOf(target);
    if (from < 0 || to < 0) return;
    all.splice(from, 1);
    all.splice(to, 0, dragging);
    try {
      localStorage.setItem(key, JSON.stringify(all));
      window.dispatchEvent(new Event("rental-order"));
    } catch {
      toast.error("Could not save row order in this browser.");
    }
    setDragging(null);
  };
  return { sorted, setDragging, drop };
}

export function useInvalidateRentals() {
  const qc = useQueryClient();
  return () => qc.invalidateQueries({ queryKey: RK });
}

/** Turns an API error into per-field messages (validation) or a toast; returns the summary. */
export function useServerErrors() {
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  return {
    fieldErrors,
    formError,
    clear: () => {
      setFieldErrors({});
      setFormError(null);
    },
    handle: (e: unknown) => {
      if (e instanceof ApiClientError) {
        setFieldErrors(e.fieldErrors ?? {});
        setFormError(e.message);
      } else {
        setFormError("Something went wrong. Please try again.");
        toast.error("Something went wrong. Please try again.");
      }
    },
  };
}

export function FormError({ message }: { message: string | null }) {
  if (!message) return null;
  return <p role="alert" className="text-sm font-medium text-error">{message}</p>;
}

export const day = (iso: string | null | undefined) => {
  if (!iso) return "—";
  const [year, month, date] = iso.slice(0, 10).split("-");
  return `${date}/${month}/${year}`;
};

export function DateInput({ id, value, onChange, min, max, required, disabled, className }: {
  id: string; value: string; onChange: (event: { target: { value: string } }) => void;
  min?: string; max?: string; required?: boolean; disabled?: boolean; className?: string;
}) {
  const picker = useRef<HTMLInputElement>(null);
  const input = useRef<HTMLInputElement>(null);
  const [draft, setDraft] = useState(value ? day(value) : "");
  const [lastValue, setLastValue] = useState(value);
  if (value !== lastValue) {
    setLastValue(value);
    setDraft(value ? day(value) : "");
  }
  const change = (text: string) => {
    setDraft(text);
    const match = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(text);
    let iso = "";
    if (match) {
      const [, d, m, y] = match;
      const date = new Date(Date.UTC(Number(y), Number(m) - 1, Number(d)));
      iso = `${y}-${m}-${d}`;
      if (date.toISOString().slice(0, 10) !== iso) iso = "";
    }
    const valid = !text || (iso && (!min || iso >= min) && (!max || iso <= max));
    input.current?.setCustomValidity(valid ? "" : "Enter a valid date in DD/MM/YYYY within the allowed range.");
    if (valid) onChange({ target: { value: iso } });
  };
  return (
    <div className="relative flex items-center">
      <Input ref={input} id={id} type="text" inputMode="numeric" placeholder="DD/MM/YYYY" value={draft}
        onChange={(e) => change(e.target.value)} required={required} disabled={disabled} maxLength={10} className={cn("pr-10", className)} />
      <input ref={picker} type="date" value={value} min={min} max={max} disabled={disabled} tabIndex={-1}
        aria-hidden="true" className="pointer-events-none absolute right-3 size-0 opacity-0"
        onChange={(e) => { input.current?.setCustomValidity(""); setDraft(e.target.value ? day(e.target.value) : ""); onChange({ target: { value: e.target.value } }); }} />
      <button type="button" aria-label="Choose date" disabled={disabled} className="absolute right-2 rounded p-1 disabled:opacity-50"
        onClick={() => {
          if (!picker.current) return;
          if (typeof picker.current.showPicker === "function") picker.current.showPicker();
          else picker.current.click();
        }}><CalendarDays className="size-4" aria-hidden /></button>
    </div>
  );
}

export function UnitStatusBadge({ status }: { status: UnitStatus }) {
  return <StatusBadge {...UNIT_STATUS[status]} />;
}
export function LeaseStatusBadge({ status }: { status: LeaseStatus }) {
  return <StatusBadge {...LEASE_STATUS[status]} />;
}
export function InvoiceStatusBadge({ status }: { status: InvoiceStatus }) {
  return <StatusBadge {...INVOICE_STATUS[status]} />;
}

export function Stat({ label, value, sub, tone = "navy" }: { label: string; value: ReactNode; sub?: ReactNode; tone?: "navy" | "amber" | "red" | "green" }) {
  const cls = { navy: "text-navy", amber: "text-amber-700", red: "text-error", green: "text-green-700" }[tone];
  return (
    <div className="rounded-xl border border-line bg-white p-4">
      <p className="text-xs text-subtle">{label}</p>
      <p className={cn("mt-1 font-heading text-2xl font-extrabold tabular-nums", cls)}>{value}</p>
      {sub && <p className="mt-0.5 text-xs text-subtle">{sub}</p>}
    </div>
  );
}

/** Small toggle-button group used for filters and choices. */
export function Pills<T extends string>({ value, onChange, options, label }: { value: T; onChange: (v: T) => void; options: { value: T; label: string }[]; label: string }) {
  return (
    <div role="group" aria-label={label} className="flex flex-wrap gap-1.5">
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={value === o.value} onClick={() => onChange(o.value)}
          className={cn("h-8 rounded-full border px-3 text-xs font-semibold transition", value === o.value ? "border-navy bg-navy text-white" : "border-line bg-white hover:border-navy/40")}>
          {o.label}
        </button>
      ))}
    </div>
  );
}

export function Money({ value, className }: { value: number | null | undefined; className?: string }) {
  return <span className={cn("tabular-nums", className)}>{formatPrice(value)}</span>;
}

/** Asks for a reason (and optionally an amount) before an irreversible action: void, cancel, waive. */
export function ReasonDialog({
  title,
  description,
  confirmLabel,
  withAmount,
  maxAmount,
  destructive,
  onSubmit,
  onClose,
}: {
  title: string;
  description: string;
  confirmLabel: string;
  withAmount?: boolean;
  maxAmount?: number;
  destructive?: boolean;
  onSubmit: (reason: string, amount?: number) => Promise<unknown>;
  onClose: () => void;
}) {
  const [reason, setReason] = useState("");
  const [amount, setAmount] = useState(maxAmount ? String(maxAmount) : "");
  const err = useServerErrors();
  const m = useMutation({
    mutationFn: () => onSubmit(reason.trim(), withAmount ? num(amount) : undefined),
    onSuccess: onClose,
    onError: err.handle,
  });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); if (!reason.trim()) return; m.mutate(); }}>
          {withAmount && (
            <Field id="rd-amount" label={maxAmount ? `Amount (up to ${formatPrice(maxAmount)})` : "Amount"} error={err.fieldErrors.amount}>
              <Input id="rd-amount" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
          )}
          <Field id="rd-reason" label="Reason" error={err.fieldErrors.reason}>
            <Input id="rd-reason" value={reason} maxLength={200} onChange={(e) => setReason(e.target.value)} autoFocus required />
          </Field>
          <FormError message={err.formError} />
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>Back</Button>
            <Button type="submit" variant={destructive ? "destructive" : "default"} disabled={m.isPending || !reason.trim()}>
              {m.isPending && <Loader2 className="animate-spin" aria-hidden />} {confirmLabel}
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

/** Record rent received against a lease (settles the oldest dues first; extra is kept as advance). */
export function PaymentDialog({ leaseId, invoiceId, suggested, onClose }: { leaseId?: number; invoiceId?: number; suggested?: number; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const [lease, setLease] = useState(leaseId ? String(leaseId) : "");
  const [amount, setAmount] = useState(suggested && suggested > 0 ? String(suggested) : "");
  const [mode, setMode] = useState<RentPaymentMode>("CASH");
  const [date, setDate] = useState(todayIso());
  const [reference, setReference] = useState("");
  const [note, setNote] = useState("");
  const err = useServerErrors();
  const running = useQuery({
    queryKey: [...RK, "leases", "pick"],
    queryFn: () => rentalApi.leases({ size: 100 }),
    enabled: !leaseId,
  });
  const pay = useMutation({
    mutationFn: () => rentalApi.recordPayment({ leaseId: Number(lease), invoiceId, amount: num(amount) ?? 0, mode, receivedOn: date, reference: reference.trim() || undefined, note: note.trim() || undefined }),
    onSuccess: (p) => {
      invalidate();
      toast.success(`Receipt ${p.receiptNumber} saved${p.advance > 0 ? ` — ${formatPrice(p.advance)} kept as advance` : ""}`);
      onClose();
    },
    onError: err.handle,
  });
  const pickable = (running.data?.content ?? []).filter((l) => l.status !== "DRAFT");
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-lg">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Record rent received</DialogTitle>
          <DialogDescription>Settles the oldest dues first{invoiceId ? " (this invoice first)" : ""}. Anything extra is kept as advance for the next invoice.</DialogDescription>
        </DialogHeader>
        <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); err.clear(); pay.mutate(); }}>
          {!leaseId && (
            <Field id="pay-lease" label="Tenant / unit" className="sm:col-span-2" error={err.fieldErrors.leaseId}>
              <NativeSelect id="pay-lease" value={lease} onChange={(e) => {
                setLease(e.target.value);
                const l = pickable.find((x) => String(x.id) === e.target.value);
                if (l && !amount) setAmount(l.outstanding > 0 ? String(l.outstanding) : "");
              }} required>
                <option value="">Choose…</option>
                {pickable.map((l) => (
                  <option key={l.id} value={l.id}>{l.tenantName} — {l.unitNumber}, {l.propertyName}{l.outstanding > 0 ? ` (due ${formatPrice(l.outstanding)})` : ""}</option>
                ))}
              </NativeSelect>
            </Field>
          )}
          <Field id="pay-amount" label="Amount (₹)" error={err.fieldErrors.amount}>
            <Input id="pay-amount" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} required autoFocus />
          </Field>
          <Field id="pay-date" label="Received on" error={err.fieldErrors.receivedOn}>
            <DateInput id="pay-date" value={date} max={todayIso()} onChange={(e) => setDate(e.target.value)} />
          </Field>
          <fieldset className="sm:col-span-2">
            <legend className="mb-1.5 text-sm font-medium">Mode</legend>
            <Pills label="Payment mode" value={mode} onChange={setMode} options={PAYMENT_MODES} />
          </fieldset>
          <Field id="pay-ref" label={mode === "CHEQUE" ? "Cheque no." : mode === "TDS" ? "TDS certificate / challan" : "Reference (UPI / UTR)"} error={err.fieldErrors.reference}>
            <Input id="pay-ref" value={reference} maxLength={100} onChange={(e) => setReference(e.target.value)} />
          </Field>
          <Field id="pay-note" label="Note (optional)">
            <Input id="pay-note" value={note} maxLength={300} onChange={(e) => setNote(e.target.value)} />
          </Field>
          <div className="sm:col-span-2"><FormError message={err.formError} /></div>
          <div className="flex justify-end gap-2 sm:col-span-2">
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={pay.isPending || !lease}>{pay.isPending && <Loader2 className="animate-spin" aria-hidden />} Save payment</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

/** One-off charge on a lease: maintenance, electricity, repairs… */
export function ChargeDialog({ leaseId, gstAvailable, onClose }: { leaseId: number; gstAvailable: boolean; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const [description, setDescription] = useState("");
  const [amount, setAmount] = useState("");
  const [dueDate, setDueDate] = useState(todayIso());
  const [applyGst, setApplyGst] = useState(false);
  const err = useServerErrors();
  const m = useMutation({
    mutationFn: () => rentalApi.addCharge({ leaseId, description: description.trim(), amount: num(amount) ?? 0, applyGst, dueDate }),
    onSuccess: (i) => {
      invalidate();
      toast.success(`Charge ${i.invoiceNumber} added`);
      onClose();
    },
    onError: err.handle,
  });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Add a charge</DialogTitle>
          <DialogDescription>Maintenance, electricity, water, repairs or any other amount the tenant owes.</DialogDescription>
        </DialogHeader>
        <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); err.clear(); m.mutate(); }}>
          <Field id="ch-desc" label="Description" error={err.fieldErrors.description}>
            <Input id="ch-desc" value={description} maxLength={200} onChange={(e) => setDescription(e.target.value)} placeholder="e.g. Electricity – Nov 2026" required autoFocus />
          </Field>
          <div className="grid grid-cols-2 gap-3">
            <Field id="ch-amt" label="Amount (₹)" error={err.fieldErrors.amount}>
              <Input id="ch-amt" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} required />
            </Field>
            <Field id="ch-due" label="Due on">
              <DateInput id="ch-due" value={dueDate} onChange={(e) => setDueDate(e.target.value)} />
            </Field>
          </div>
          {gstAvailable && (
            <label className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={applyGst} onChange={(e) => setApplyGst(e.target.checked)} className="size-4 accent-navy" /> Add GST at the lease&apos;s rate
            </label>
          )}
          <FormError message={err.formError} />
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={m.isPending}>{m.isPending && <Loader2 className="animate-spin" aria-hidden />} Add charge</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

/** Invoice detail with its payments and actions. */
export function InvoiceDialog({ id, onClose }: { id: number; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const inv = useQuery({ queryKey: [...RK, "invoice", id], queryFn: () => rentalApi.invoice(id) });
  const [action, setAction] = useState<"pay" | "waive" | "cancel" | null>(null);
  const remind = useMutation({
    mutationFn: () => rentalApi.remind(id),
    onSuccess: () => toast.success("Reminder sent to the tenant"),
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not send reminder"),
  });
  const i = inv.data;
  const open = i && i.status !== "CANCELLED" && i.balance > 0;
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{i ? `${i.invoiceNumber} · ${i.description}` : "Invoice"}</DialogTitle>
          <DialogDescription>{i ? `${i.tenantName} — ${i.unitNumber}, ${i.propertyName}` : "Loading…"}</DialogDescription>
        </DialogHeader>
        {i && (
          <div className="space-y-4">
            <div className="flex flex-wrap items-center gap-3">
              <InvoiceStatusBadge status={i.status} />
              <span className="text-sm text-subtle">Issued {day(i.issueDate)} · Due {day(i.dueDate)}{i.daysOverdue > 0 && <span className="font-semibold text-error"> · {i.daysOverdue} days late</span>}</span>
            </div>
            <dl className="grid grid-cols-2 gap-x-6 gap-y-1.5 rounded-lg bg-surface p-4 text-sm sm:grid-cols-3">
              <dt className="text-subtle">{i.type === "RENT" ? "Rent" : "Amount"}</dt><dd className="text-right tabular-nums sm:col-span-2">{formatPrice(i.baseAmount)}</dd>
              {i.gstAmount > 0 && <><dt className="text-subtle">GST</dt><dd className="text-right tabular-nums sm:col-span-2">{formatPrice(i.gstAmount)}</dd></>}
              {i.lateFee > 0 && <><dt className="text-subtle">Late fee</dt><dd className="text-right tabular-nums sm:col-span-2">{formatPrice(i.lateFee)}</dd></>}
              {i.waivedAmount > 0 && <><dt className="text-subtle">Waived</dt><dd className="text-right tabular-nums sm:col-span-2">− {formatPrice(i.waivedAmount)}</dd></>}
              <dt className="font-semibold">Total</dt><dd className="text-right font-semibold tabular-nums sm:col-span-2">{formatPrice(i.totalAmount)}</dd>
              <dt className="text-subtle">Paid</dt><dd className="text-right tabular-nums sm:col-span-2">{formatPrice(i.paidAmount)}</dd>
              <dt className="font-semibold">Balance</dt><dd className={cn("text-right font-bold tabular-nums sm:col-span-2", i.balance > 0 ? "text-amber-700" : "text-green-700")}>{formatPrice(i.balance)}</dd>
            </dl>
            {i.payments && i.payments.length > 0 && (
              <div>
                <h3 className="mb-1.5 text-sm font-bold text-navy">Payments</h3>
                <ul className="divide-y divide-line rounded-lg border border-line text-sm">
                  {i.payments.map((p) => (
                    <li key={`${p.paymentId}-${p.amount}`} className="flex justify-between px-3 py-2">
                      <span>{day(p.receivedOn)} · {p.receiptNumber} · {p.mode.replace("_", " ").toLowerCase()}</span>
                      <span className="tabular-nums">{formatPrice(p.amount)}</span>
                    </li>
                  ))}
                </ul>
              </div>
            )}
            {i.notes && <p className="whitespace-pre-line rounded-lg border border-line p-3 text-xs text-subtle">{i.notes}</p>}
            <div className="flex flex-wrap justify-end gap-2">
              {open && <Button variant="outline" onClick={() => remind.mutate()} disabled={remind.isPending}>Send reminder</Button>}
              {open && <Button variant="outline" onClick={() => setAction("waive")}>Waive</Button>}
              {i.status !== "CANCELLED" && i.paidAmount === 0 && <Button variant="outline" onClick={() => setAction("cancel")}>Cancel invoice</Button>}
              {open && <Button onClick={() => setAction("pay")}>Record payment</Button>}
            </div>
          </div>
        )}
        {action === "pay" && i && <PaymentDialog leaseId={i.leaseId} invoiceId={i.id} suggested={i.balance} onClose={() => setAction(null)} />}
        {action === "waive" && i && (
          <ReasonDialog title="Waive amount" description="Forgive part or all of the balance, e.g. the late fee. This is recorded on the invoice." confirmLabel="Waive"
            withAmount maxAmount={i.balance} onClose={() => setAction(null)}
            onSubmit={async (reason, amount) => { await rentalApi.waive(i.id, amount ?? 0, reason); invalidate(); toast.success("Amount waived"); }} />
        )}
        {action === "cancel" && i && (
          <ReasonDialog title="Cancel this invoice?" description="Use this only for an invoice raised by mistake. For rent, the month can be raised again with the lease's current terms. To forgive rent, waive it instead." confirmLabel="Cancel invoice"
            destructive onClose={() => setAction(null)}
            onSubmit={async (reason) => { await rentalApi.cancelInvoice(i.id, reason); invalidate(); toast.success("Invoice cancelled"); }} />
        )}
      </DialogContent>
    </Dialog>
  );
}
