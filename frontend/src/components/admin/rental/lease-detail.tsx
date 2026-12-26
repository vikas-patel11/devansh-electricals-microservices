"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { CalendarClock, DoorOpen, IndianRupee, Loader2, Pencil, Play, Plus, RotateCcw, TrendingUp, Undo2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState, type ReactNode } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { LeaseFormDialog } from "@/components/admin/rental/forms";
import {
  ChargeDialog, DateInput, day, FormError, InvoiceDialog, InvoiceStatusBadge, LeaseStatusBadge, PaymentDialog, Pills, ReasonDialog, RK, Stat,
  useInvalidateRentals, useServerErrors,
} from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiClientError } from "@/lib/api/client";
import { rentalApi } from "@/lib/api/rental";
import { cn } from "@/lib/utils";
import { addDays, todayIso } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import { DEPOSIT_TXN, MODE_LABEL, PAYMENT_MODES, monthLabel, num, rentCycleMonth, unitTypeLabel } from "@/lib/utils/rental";
import type { DepositTxnType, Lease, RentChange, RentPaymentMode } from "@/types/rental";

type Tab = "invoices" | "payments" | "statement" | "deposit" | "rent";

/** Small form dialog for the lease actions below. */
function ActionDialog({ title, description, submitLabel, onClose, onSubmit, children }: {
  title: string; description: string; submitLabel: string; onClose: () => void; onSubmit: () => Promise<unknown>; children: ReactNode;
}) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const m = useMutation({ mutationFn: onSubmit, onSuccess: () => { invalidate(); onClose(); }, onError: err.handle });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        <form className="space-y-3" onSubmit={(e) => { e.preventDefault(); err.clear(); m.mutate(); }}>
          {children}
          {Object.values(err.fieldErrors).length > 0 && <FormError message={Object.values(err.fieldErrors).join(" ")} />}
          <FormError message={err.formError} />
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={m.isPending}>{m.isPending && <Loader2 className="animate-spin" aria-hidden />} {submitLabel}</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function NoticeDialog({ lease, onClose }: { lease: Lease; onClose: () => void }) {
  const [given, setGiven] = useState(todayIso());
  const [vacate, setVacate] = useState(() => {
    const d = addDays(todayIso(), lease.noticePeriodDays);
    return d > lease.endDate ? lease.endDate : d;
  });
  const [note, setNote] = useState("");
  return (
    <ActionDialog title="Record notice to vacate" submitLabel="Save notice" onClose={onClose}
      description="Rent is billed up to the move-out date. Unpaid rent for later days is cancelled and that month is re-raised for the days stayed."
      onSubmit={async () => { await rentalApi.notice(lease.id, { noticeGivenOn: given, vacateOn: vacate, note: note.trim() || undefined }); toast.success("Notice recorded"); }}>
      <div className="grid grid-cols-2 gap-3">
        <Field id="n-given" label="Notice given on"><DateInput id="n-given" value={given} onChange={(e) => setGiven(e.target.value)} required /></Field>
        <Field id="n-vacate" label="Moving out on"><DateInput id="n-vacate" value={vacate} max={lease.endDate} onChange={(e) => setVacate(e.target.value)} required /></Field>
      </div>
      <Field id="n-note" label="Note (optional)"><Input id="n-note" value={note} maxLength={300} onChange={(e) => setNote(e.target.value)} /></Field>
    </ActionDialog>
  );
}

function CloseDialog({ lease, onClose }: { lease: Lease; onClose: () => void }) {
  const [date, setDate] = useState(lease.vacateOn ?? todayIso());
  const [reason, setReason] = useState("");
  return (
    <ActionDialog title="Tenant moved out" submitLabel="Close lease" onClose={onClose}
      description={`The unit becomes vacant. Any dues (${formatPrice(lease.outstanding)} now) stay on record and can still be collected; settle the deposit (${formatPrice(lease.depositHeld)} held) from the Deposit tab.`}
      onSubmit={async () => { await rentalApi.close(lease.id, { closedOn: date, reason: reason.trim() || undefined }); toast.success("Lease closed"); }}>
      <Field id="c-date" label="Moved out on"><DateInput id="c-date" value={date} onChange={(e) => setDate(e.target.value)} required /></Field>
      <Field id="c-reason" label="Reason (optional)"><Input id="c-reason" value={reason} maxLength={300} onChange={(e) => setReason(e.target.value)} /></Field>
    </ActionDialog>
  );
}

function RenewDialog({ lease, onClose, onDone }: { lease: Lease; onClose: () => void; onDone: (l: Lease) => void }) {
  const start = addDays(lease.endDate, 1);
  const [startDate, setStartDate] = useState(start);
  const [endDate, setEndDate] = useState(addDays(start, 334));
  const suggested = lease.escalationPercent > 0 ? Math.round(lease.monthlyRent * (1 + lease.escalationPercent / 100)) : lease.monthlyRent;
  const [rent, setRent] = useState(String(suggested));
  const [deposit, setDeposit] = useState(String(lease.securityDeposit));
  const [transfer, setTransfer] = useState(true);
  return (
    <ActionDialog title="Renew agreement" submitLabel="Renew" onClose={onClose}
      description="Creates the next lease for the same tenant and unit. Unpaid dues and advances carry over."
      onSubmit={async () => {
        const l = await rentalApi.renew(lease.id, { startDate, endDate, monthlyRent: num(rent) ?? 0, securityDeposit: num(deposit), transferDeposit: transfer });
        toast.success(`Renewed as ${l.leaseNumber}`);
        onDone(l);
      }}>
      <div className="grid grid-cols-2 gap-3">
        <Field id="r-start" label="New start"><DateInput id="r-start" value={startDate} onChange={(e) => setStartDate(e.target.value)} required /></Field>
        <Field id="r-end" label="New end"><DateInput id="r-end" value={endDate} onChange={(e) => setEndDate(e.target.value)} required /></Field>
        <Field id="r-rent" label="New monthly rent (₹)" hint={lease.escalationPercent > 0 ? `+${lease.escalationPercent}% on ${formatPrice(lease.monthlyRent)}` : undefined}>
          <Input id="r-rent" inputMode="decimal" value={rent} onChange={(e) => setRent(e.target.value)} required />
        </Field>
        <Field id="r-dep" label="Security deposit (₹)"><Input id="r-dep" inputMode="decimal" value={deposit} onChange={(e) => setDeposit(e.target.value)} /></Field>
      </div>
      <label className="flex items-center gap-2 text-sm">
        <input type="checkbox" className="size-4 accent-navy" checked={transfer} onChange={(e) => setTransfer(e.target.checked)} /> Move the deposit held ({formatPrice(lease.depositHeld)}) to the new lease
      </label>
    </ActionDialog>
  );
}

function RentChangeDialog({ lease, change, onClose }: { lease: Lease; change?: RentChange; onClose: () => void }) {
  const [date, setDate] = useState(change?.effectiveFrom ?? (addDays(todayIso(), 1) > lease.startDate ? addDays(todayIso(), 1) : lease.startDate));
  const [rent, setRent] = useState(change ? String(change.newRent) : "");
  const [reason, setReason] = useState(change?.reason ?? "");
  return (
    <ActionDialog title={change ? "Edit rent step" : "Change rent"} submitLabel="Save" onClose={onClose}
      description="A rent change applies from the first cycle starting on or after its effective date. Invoices already raised don't change."
      onSubmit={async () => {
        const body = { effectiveFrom: date, newRent: num(rent) ?? 0, reason: reason.trim() || undefined };
        if (change) await rentalApi.updateRentChange(lease.id, change.id, body);
        else await rentalApi.changeRent(lease.id, body);
        toast.success("Rent change saved");
      }}>
      <div className="grid grid-cols-2 gap-3">
        <Field id="rc-date" label="Effective from"><DateInput id="rc-date" value={date} min={lease.startDate} max={lease.endDate} onChange={(e) => setDate(e.target.value)} required /></Field>
        <Field id="rc-rent" label={`New rent (now ${formatPrice(lease.monthlyRent)})`}><Input id="rc-rent" inputMode="decimal" value={rent} onChange={(e) => setRent(e.target.value)} required autoFocus /></Field>
      </div>
      <Field id="rc-reason" label="Reason"><Input id="rc-reason" value={reason} maxLength={200} onChange={(e) => setReason(e.target.value)} placeholder="e.g. Annual revision" /></Field>
    </ActionDialog>
  );
}

const DEPOSIT_ACTIONS: { value: DepositTxnType; label: string }[] = [
  { value: "RECEIVED", label: "Received" },
  { value: "ADJUSTED_TO_RENT", label: "Use for dues" },
  { value: "DEDUCTION", label: "Deduct" },
  { value: "REFUNDED", label: "Refund" },
  { value: "FORFEITED", label: "Forfeit" },
];

function DepositDialog({ lease, held, onClose }: { lease: Lease; held: number; onClose: () => void }) {
  const [type, setType] = useState<DepositTxnType>(held > 0 && !lease.status.match(/ACTIVE|NOTICE/) ? "REFUNDED" : "RECEIVED");
  const [amount, setAmount] = useState("");
  const [date, setDate] = useState(todayIso());
  const [mode, setMode] = useState<RentPaymentMode>("UPI");
  const [reference, setReference] = useState("");
  const [note, setNote] = useState("");
  const needsMode = type === "RECEIVED" || type === "REFUNDED";
  return (
    <ActionDialog title="Security deposit" submitLabel="Save" onClose={onClose}
      description={`Held now: ${formatPrice(held)}. 'Use for dues' pays this lease's oldest dues from the deposit and issues a receipt.`}
      onSubmit={async () => {
        await rentalApi.addDeposit(lease.id, { type, amount: num(amount) ?? 0, txnDate: date, mode: needsMode ? mode : undefined, reference: reference.trim() || undefined, note: note.trim() || undefined });
        toast.success("Deposit updated");
      }}>
      <Pills label="What happened" value={type} onChange={setType} options={DEPOSIT_ACTIONS} />
      <div className="grid grid-cols-2 gap-3">
        <Field id="dp-amt" label="Amount (₹)"><Input id="dp-amt" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} required autoFocus /></Field>
        <Field id="dp-date" label="Date"><DateInput id="dp-date" value={date} max={todayIso()} onChange={(e) => setDate(e.target.value)} /></Field>
        {needsMode && (
          <Field id="dp-mode" label="Mode">
            <NativeSelect id="dp-mode" value={mode} onChange={(e) => setMode(e.target.value as RentPaymentMode)}>
              {PAYMENT_MODES.filter((m) => m.value !== "TDS").map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
            </NativeSelect>
          </Field>
        )}
        {needsMode && <Field id="dp-ref" label="Reference"><Input id="dp-ref" value={reference} maxLength={100} onChange={(e) => setReference(e.target.value)} /></Field>}
      </div>
      <Field id="dp-note" label={type === "DEDUCTION" ? "What was deducted for" : "Note (optional)"}><Input id="dp-note" value={note} maxLength={300} onChange={(e) => setNote(e.target.value)} required={type === "DEDUCTION"} /></Field>
    </ActionDialog>
  );
}

function Term({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-xs text-subtle">{label}</dt>
      <dd className="text-sm font-medium">{children}</dd>
    </div>
  );
}

function LeaseDetail({ id }: { id: number }) {
  const router = useRouter();
  const invalidate = useInvalidateRentals();
  const [tab, setTab] = useState<Tab>("invoices");
  const [dialog, setDialog] = useState<"edit" | "notice" | "close" | "renew" | "rent" | "deposit" | "pay" | "charge" | "delete" | null>(null);
  const [invoiceId, setInvoiceId] = useState<number | null>(null);
  const [voiding, setVoiding] = useState<number | null>(null);
  const [editingRent, setEditingRent] = useState<RentChange | null>(null);
  const [deletingRent, setDeletingRent] = useState<RentChange | null>(null);

  const lease = useQuery({ queryKey: [...RK, "lease", id], queryFn: () => rentalApi.lease(id) });
  const invoices = useQuery({ queryKey: [...RK, "lease", id, "invoices"], queryFn: () => rentalApi.invoices({ leaseId: id, size: 100 }), enabled: tab === "invoices" });
  const payments = useQuery({ queryKey: [...RK, "lease", id, "payments"], queryFn: () => rentalApi.payments({ leaseId: id, includeVoided: true, size: 100 }), enabled: tab === "payments" });
  const statement = useQuery({ queryKey: [...RK, "lease", id, "statement"], queryFn: () => rentalApi.statement(id), enabled: tab === "statement" });
  const deposit = useQuery({ queryKey: [...RK, "lease", id, "deposit"], queryFn: () => rentalApi.deposit(id) });
  const rentHistory = useQuery({ queryKey: [...RK, "lease", id, "rent"], queryFn: () => rentalApi.rentChanges(id), enabled: tab === "rent" });

  const activate = useMutation({
    mutationFn: () => rentalApi.activate(id),
    onSuccess: () => { invalidate(); toast.success("Lease activated — current rent cycle checked"); },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not activate"),
  });
  const withdraw = useMutation({
    mutationFn: () => rentalApi.withdrawNotice(id),
    onSuccess: () => { invalidate(); toast.success("Notice withdrawn"); },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not withdraw notice"),
  });
  const remove = useMutation({
    mutationFn: () => rentalApi.deleteDraft(id),
    onSuccess: () => { invalidate(); toast.success("Draft deleted"); router.push("/admin/rentals/leases"); },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not delete"),
  });
  const removeRent = useMutation({
    mutationFn: (changeId: number) => rentalApi.deleteRentChange(id, changeId),
    onSuccess: () => { invalidate(); setDeletingRent(null); toast.success("Rent step deleted"); },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not delete rent step"),
  });

  if (lease.isError) return <ErrorState title="Lease not found" description="It may have been a draft that was deleted." action={<Button onClick={() => router.push("/admin/rentals/leases")}>Back to leases</Button>} />;
  const l = lease.data;
  if (!l) return <Skeleton className="h-96 rounded-xl" />;
  const running = l.status === "ACTIVE" || l.status === "NOTICE";
  const held = deposit.data?.held ?? l.depositHeld;

  return (
    <>
      <AdminPageHeader
        title={`${l.tenantName} · ${l.unitNumber}`}
        description={`${l.leaseNumber} · ${unitTypeLabel(l.unitType)} ${l.unitNumber}, ${l.propertyName}`}
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/leases", label: "Leases" }, { href: `/admin/rentals/leases/${id}`, label: l.leaseNumber }]}
        actions={
          <>
            {l.status === "DRAFT" && <Button variant="outline" onClick={() => setDialog("delete")}>Delete draft</Button>}
            {(l.status === "DRAFT" || running) && <Button variant="outline" onClick={() => setDialog("edit")}><Pencil aria-hidden /> Edit</Button>}
            {l.status === "DRAFT" && <Button onClick={() => activate.mutate()} disabled={activate.isPending}><Play aria-hidden /> Activate</Button>}
            {running && <Button variant="outline" onClick={() => setDialog("rent")}><TrendingUp aria-hidden /> Change rent</Button>}
            {l.status === "ACTIVE" && <Button variant="outline" onClick={() => setDialog("notice")}><CalendarClock aria-hidden /> Notice</Button>}
            {l.status === "NOTICE" && <Button variant="outline" onClick={() => withdraw.mutate()} disabled={withdraw.isPending}><Undo2 aria-hidden /> Withdraw notice</Button>}
            {running && <Button variant="outline" onClick={() => setDialog("renew")}><RotateCcw aria-hidden /> Renew</Button>}
            {running && <Button variant="outline" onClick={() => setDialog("close")}><DoorOpen aria-hidden /> Moved out</Button>}
            {l.status !== "DRAFT" && <Button onClick={() => setDialog("pay")}><IndianRupee aria-hidden /> Record rent</Button>}
          </>
        }
      />

      <div className="mb-5 flex flex-wrap items-center gap-2">
        <LeaseStatusBadge status={l.status} />
        {l.status === "NOTICE" && l.vacateOn && <span className="text-sm text-subtle">Moving out on {day(l.vacateOn)}</span>}
        {l.closedOn && <span className="text-sm text-subtle">Closed {day(l.closedOn)}{l.closeReason ? ` — ${l.closeReason}` : ""}</span>}
        {l.renewedFromLeaseId && <Link href={`/admin/rentals/leases/${l.renewedFromLeaseId}`} className="text-sm text-navy hover:underline">← Previous lease</Link>}
        {l.renewedToLeaseId && <Link href={`/admin/rentals/leases/${l.renewedToLeaseId}`} className="text-sm text-navy hover:underline">Renewed lease →</Link>}
        {running && l.daysToExpiry != null && l.daysToExpiry <= 60 && (
          <span className={cn("text-sm font-semibold", l.daysToExpiry < 0 ? "text-error" : "text-amber-700")}>
            {l.daysToExpiry < 0 ? `Agreement ended ${-l.daysToExpiry} days ago — renew or close it` : `Agreement ends in ${l.daysToExpiry} days`}
          </span>
        )}
      </div>

      <section className="mb-5 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Monthly rent" value={formatPrice(l.monthlyRent)} sub={l.gstApplicable ? `+ ${l.gstRatePercent}% GST` : "No GST"} />
        <Stat label="Outstanding" value={formatPrice(l.outstanding)} tone={l.overdue > 0 ? "red" : l.outstanding > 0 ? "amber" : "navy"} sub={l.overdue > 0 ? `${formatPrice(l.overdue)} overdue` : undefined} />
        <Stat label="Advance" value={formatPrice(l.advance)} tone={l.advance > 0 ? "green" : "navy"} />
        <Stat label="Deposit held" value={formatPrice(held)} sub={`Agreed ${formatPrice(l.securityDeposit)}${deposit.data && deposit.data.pendingToCollect > 0 ? ` · ${formatPrice(deposit.data.pendingToCollect)} to collect` : ""}`} />
      </section>

      <dl className="mb-6 grid grid-cols-2 gap-4 rounded-xl border border-line bg-white p-4 md:grid-cols-4 lg:grid-cols-6">
        <Term label="Term">{day(l.startDate)} – {day(l.endDate)}</Term>
        <Term label="Rent due">{l.rentDueTiming === "CYCLE_START" ? "Cycle start" : "Day after cycle ends"} for new invoices{l.graceDays > 0 ? ` (+${l.graceDays} grace)` : ""}</Term>
        <Term label="Late fee">{l.lateFeeType === "NONE" ? "None" : l.lateFeeType === "FLAT" ? formatPrice(l.lateFeeValue) : `${l.lateFeeValue}% of unpaid`}</Term>
        <Term label="Escalation">{l.escalationPercent > 0 ? `${l.escalationPercent}% every ${l.escalationIntervalMonths} months` : "None"}{l.nextEscalationDate && <span className="block text-xs text-subtle">next {day(l.nextEscalationDate)}</span>}</Term>
        <Term label={l.lockInMonths > 0 ? "Lock-in / notice" : "Notice period"}>{l.lockInMonths > 0 ? `${l.lockInMonths} months / ` : ""}{l.noticePeriodDays} days</Term>
        <Term label="Tenant contact">{l.tenantPhone ?? "—"}{l.tenantEmail ? <span className="block truncate text-xs text-subtle">{l.tenantEmail}</span> : <span className="block text-xs text-amber-700">no email — no reminders</span>}</Term>
      </dl>

      <div className="mb-3 flex flex-wrap items-center justify-between gap-3">
        <Pills label="Section" value={tab} onChange={setTab} options={[
          { value: "invoices", label: "Invoices" }, { value: "payments", label: "Payments" }, { value: "statement", label: "Statement" },
          { value: "deposit", label: "Deposit" }, { value: "rent", label: "Rent history" },
        ]} />
        {tab === "invoices" && l.status !== "DRAFT" && <Button size="sm" variant="outline" onClick={() => setDialog("charge")}><Plus aria-hidden /> Add charge</Button>}
        {tab === "deposit" && l.status !== "DRAFT" && <Button size="sm" variant="outline" onClick={() => setDialog("deposit")}><Plus aria-hidden /> Deposit entry</Button>}
      </div>

      {tab === "invoices" && (
        <AdminTable head={["Invoice", "For", "Due", "Total", "Paid", "Balance", "Status"]} minWidth="50rem">
          {invoices.isLoading ? <TableMessage colSpan={7}>Loading…</TableMessage> : !invoices.data?.content.length ? (
            <TableMessage colSpan={7}>{l.status === "DRAFT" ? "Rent is raised once the lease is activated." : "No invoices yet."}</TableMessage>
          ) : invoices.data.content.map((i) => (
            <tr key={i.id} className={cn("cursor-pointer hover:bg-surface", i.status === "CANCELLED" && "opacity-50")} onClick={() => setInvoiceId(i.id)}>
              <Td className="font-mono text-xs">{i.invoiceNumber}</Td>
              <Td>{i.type === "RENT" && i.periodStart && i.periodEnd ? monthLabel(rentCycleMonth(i.periodStart, i.periodEnd)) : i.description}{i.type === "RENT" && i.periodStart && i.periodEnd && <span className="block whitespace-nowrap text-xs text-subtle">{day(i.periodStart)} – {day(i.periodEnd)}</span>}{i.lateFee > 0 && <span className="block text-xs text-error">incl. late fee {formatPrice(i.lateFee)}</span>}</Td>
              <Td className="whitespace-nowrap">{day(i.dueDate)}</Td>
              <Td className="tabular-nums">{formatPrice(i.totalAmount)}</Td>
              <Td className="tabular-nums">{formatPrice(i.paidAmount)}</Td>
              <Td className="font-semibold tabular-nums">{i.balance > 0 ? formatPrice(i.balance) : "—"}</Td>
              <Td><InvoiceStatusBadge status={i.status} /></Td>
            </tr>
          ))}
        </AdminTable>
      )}

      {tab === "payments" && (
        <AdminTable head={["Receipt", "Received", "Mode", "Reference", "Amount", "Settled", ""]} minWidth="50rem">
          {payments.isLoading ? <TableMessage colSpan={7}>Loading…</TableMessage> : !payments.data?.content.length ? <TableMessage colSpan={7}>No payments yet.</TableMessage> : payments.data.content.map((p) => (
            <tr key={p.id} className={cn(p.voided && "opacity-50")}>
              <Td className="font-mono text-xs">{p.receiptNumber}{p.voided && <span className="block font-sans text-error">Voided: {p.voidReason}</span>}</Td>
              <Td className="whitespace-nowrap">{day(p.receivedOn)}</Td>
              <Td>{MODE_LABEL[p.mode]}</Td>
              <Td className="text-subtle">{p.reference ?? "—"}</Td>
              <Td className="font-semibold tabular-nums">{formatPrice(p.amount)}</Td>
              <Td className="text-xs">{p.voided ? "—" : p.advance > 0 ? <span className="text-green-700">{formatPrice(p.advance)} advance</span> : "Fully applied"}</Td>
              <Td>{!p.voided && <Button size="sm" variant="ghost" onClick={() => setVoiding(p.id)}>Void</Button>}</Td>
            </tr>
          ))}
        </AdminTable>
      )}

      {tab === "statement" && (
        <>
          {statement.data && (
            <p className="mb-2 text-sm text-subtle">
              Billed {formatPrice(statement.data.totalBilled)} · Paid {formatPrice(statement.data.totalPaid)} · Balance <strong className="text-ink">{formatPrice(statement.data.closingBalance)}</strong>
              {l.renewedFromLeaseId && " · includes previous leases"}
            </p>
          )}
          <AdminTable head={["Date", "Entry", "Ref", "Debit (+)", "Credit (−)", "Balance"]} minWidth="46rem">
            {statement.isLoading ? <TableMessage colSpan={6}>Loading…</TableMessage> : !statement.data?.entries.length ? <TableMessage colSpan={6}>No entries yet.</TableMessage> : statement.data.entries.map((e, n) => (
              <tr key={`${e.kind}-${e.refId}-${n}`}>
                <Td className="whitespace-nowrap">{day(e.date)}</Td>
                <Td>{e.description}</Td>
                <Td className="font-mono text-xs">{e.reference}</Td>
                <Td className="tabular-nums">{e.debit != null ? formatPrice(e.debit) : ""}</Td>
                <Td className="tabular-nums">{e.credit != null ? formatPrice(e.credit) : ""}</Td>
                <Td className={cn("font-semibold tabular-nums", e.balance < 0 && "text-green-700")}>{e.balance < 0 ? `${formatPrice(-e.balance)} adv` : formatPrice(e.balance)}</Td>
              </tr>
            ))}
          </AdminTable>
        </>
      )}

      {tab === "deposit" && (
        <>
          {deposit.data && (
            <p className="mb-2 text-sm text-subtle">
              Agreed {formatPrice(deposit.data.agreed)} · Received {formatPrice(deposit.data.received)} · Refunded {formatPrice(deposit.data.refunded)} · Used {formatPrice(deposit.data.deducted + deposit.data.adjustedToRent)} · <strong className="text-ink">Held {formatPrice(deposit.data.held)}</strong>
            </p>
          )}
          <AdminTable head={["Date", "Entry", "Mode / ref", "Note", "Amount"]} minWidth="40rem">
            {!deposit.data?.transactions.length ? <TableMessage colSpan={5}>{deposit.isLoading ? "Loading…" : "No deposit recorded yet."}</TableMessage> : deposit.data.transactions.map((t) => (
              <tr key={t.id}>
                <Td className="whitespace-nowrap">{t.txnDate ? day(t.txnDate) : "Unknown"}</Td>
                <Td>{DEPOSIT_TXN[t.type].label}</Td>
                <Td className="text-subtle">{[t.mode && MODE_LABEL[t.mode], t.reference].filter(Boolean).join(" · ") || "—"}</Td>
                <Td className="text-subtle">{t.note ?? "—"}</Td>
                <Td className={cn("font-semibold tabular-nums", DEPOSIT_TXN[t.type].inflow ? "text-green-700" : "text-amber-700")}>{DEPOSIT_TXN[t.type].inflow ? "+" : "−"} {formatPrice(t.amount)}</Td>
              </tr>
            ))}
          </AdminTable>
        </>
      )}

      {tab === "rent" && (
        <AdminTable head={["Effective from", "Old rent", "New rent", "Reason", "Status", ""]} minWidth="40rem">
          {!rentHistory.data?.length ? <TableMessage colSpan={6}>{rentHistory.isLoading ? "Loading…" : "Rent hasn't changed."}</TableMessage> : rentHistory.data.map((c) => (
            <tr key={c.id}>
              <Td className="whitespace-nowrap">{day(c.effectiveFrom)}</Td>
              <Td className="tabular-nums">{formatPrice(c.oldRent)}</Td>
              <Td className="font-semibold tabular-nums">{formatPrice(c.newRent)}</Td>
              <Td>{c.reason ?? "—"}</Td>
              <Td className="text-xs">{c.applied ? "Applied" : "Scheduled"}</Td>
              <Td>{(running || l.status === "DRAFT") && !c.applied && c.effectiveFrom > todayIso() && <div className="flex gap-1">
                <Button size="sm" variant="ghost" onClick={() => setEditingRent(c)}>Edit</Button>
                <Button size="sm" variant="ghost" onClick={() => setDeletingRent(c)}>Delete</Button>
              </div>}</Td>
            </tr>
          ))}
        </AdminTable>
      )}

      {dialog === "edit" && <LeaseFormDialog lease={l} onClose={() => setDialog(null)} />}
      {dialog === "notice" && <NoticeDialog lease={l} onClose={() => setDialog(null)} />}
      {dialog === "close" && <CloseDialog lease={l} onClose={() => setDialog(null)} />}
      {dialog === "renew" && <RenewDialog lease={l} onClose={() => setDialog(null)} onDone={(n) => router.push(`/admin/rentals/leases/${n.id}`)} />}
      {dialog === "rent" && <RentChangeDialog lease={l} onClose={() => setDialog(null)} />}
      {editingRent && <RentChangeDialog lease={l} change={editingRent} onClose={() => setEditingRent(null)} />}
      <ConfirmDialog open={Boolean(deletingRent)} onOpenChange={(open) => !open && setDeletingRent(null)} title="Delete rent step?"
        description="This removes the scheduled future rent change." confirmLabel="Delete" destructive pending={removeRent.isPending}
        onConfirm={() => deletingRent && removeRent.mutate(deletingRent.id)} />
      {dialog === "deposit" && <DepositDialog lease={l} held={held} onClose={() => setDialog(null)} />}
      {dialog === "pay" && <PaymentDialog leaseId={l.id} suggested={l.outstanding} onClose={() => setDialog(null)} />}
      {dialog === "charge" && <ChargeDialog leaseId={l.id} gstAvailable={l.gstApplicable} onClose={() => setDialog(null)} />}
      <ConfirmDialog open={dialog === "delete"} onOpenChange={(o) => !o && setDialog(null)} title="Delete this draft?" description="The draft lease is removed. Nothing has been billed on it."
        confirmLabel="Delete" destructive pending={remove.isPending} onConfirm={() => remove.mutate()} />
      {invoiceId && <InvoiceDialog id={invoiceId} onClose={() => setInvoiceId(null)} />}
      {voiding && (
        <ReasonDialog title="Void this payment?" description="Use for a payment entered by mistake or a bounced cheque. The invoices it paid become due again." confirmLabel="Void payment" destructive
          onClose={() => setVoiding(null)}
          onSubmit={async (reason) => { await rentalApi.voidPayment(voiding, reason); invalidate(); toast.success("Payment voided"); }} />
      )}
    </>
  );
}

/** Lease page body: terms, money, actions, and invoices / payments / statement / deposit / rent history. */
export function LeaseDetailView({ id }: { id: number }) {
  return (
    <RequireRole roles={["ADMIN"]}>
      <LeaseDetail id={id} />
    </RequireRole>
  );
}
