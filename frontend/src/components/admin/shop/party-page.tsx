"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Eye, IndianRupee, Loader2, Pencil, Plus, Search, Trash2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { Field } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useSession } from "@/hooks/use-session";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatDay, todayIso } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { stateName } from "@/lib/utils/gst";
import type { AccountEntryType, Party, PartyKind, PaymentMode } from "@/types/api";
import { PARTY_WORDS, PartyFormDialog } from "./party-form-dialog";

const ENTRY_LABEL: Record<AccountEntryType, string> = {
  OPENING_BALANCE: "Opening balance",
  SALE: "Bill",
  SALE_RETURN: "Items returned",
  SALE_CANCELLED: "Bill cancelled",
  PAYMENT_RECEIVED: "Payment received",
  REFUND_PAID: "Refund paid",
  PURCHASE: "Purchase",
  PAYMENT_MADE: "Payment made",
  ADJUSTMENT: "Adjustment",
};

const MODES: { value: PaymentMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CARD", label: "Card" },
];

function BalanceText({ kind, balance }: { kind: PartyKind; balance: number }) {
  if (balance === 0) return <span className="text-subtle">Settled</span>;
  const w = PARTY_WORDS[kind];
  return balance > 0 ? (
    <span className="font-semibold text-amber-700" title={w.owes}>{formatPrice(balance)} due</span>
  ) : (
    <span className="font-semibold text-green-700" title={w.advance}>{formatPrice(-balance)} advance</span>
  );
}

function PaymentForm({ kind, party, onDone }: { kind: PartyKind; party: Party; onDone: () => void }) {
  const qc = useQueryClient();
  const [amount, setAmount] = useState(party.balance > 0 ? String(party.balance) : "");
  const [mode, setMode] = useState<PaymentMode>("CASH");
  const [date, setDate] = useState(todayIso());
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);
  const pay = useMutation({
    mutationFn: () => shopApi.recordPayment(kind, party.id, { amount: Number(amount), mode, date, note: note.trim() || undefined }),
    onSuccess: (e) => {
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      toast.success(`Payment recorded — balance now ${formatPrice(e.balanceAfter)}`);
      onDone();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  return (
    <form className="grid gap-3 rounded-lg border border-line bg-surface/50 p-3 sm:grid-cols-4"
      onSubmit={(e) => { e.preventDefault(); const n = Number(amount); if (!Number.isFinite(n) || n <= 0) return setError("Enter an amount"); setError(null); pay.mutate(); }}>
      <Field id="pay-amt" label={kind === "CUSTOMER" ? "Amount received" : "Amount paid"}>
        <Input id="pay-amt" inputMode="decimal" value={amount} onChange={(e) => setAmount(e.target.value)} autoFocus className="h-9 bg-white" />
      </Field>
      <Field id="pay-date" label="Date">
        <Input id="pay-date" type="date" value={date} max={todayIso()} onChange={(e) => setDate(e.target.value || todayIso())} className="h-9 bg-white" />
      </Field>
      <fieldset className="sm:col-span-2">
        <legend className="mb-1.5 text-sm font-medium">Mode</legend>
        <div className="flex flex-wrap gap-1.5">
          {MODES.map((m) => (
            <button key={m.value} type="button" aria-pressed={mode === m.value} onClick={() => setMode(m.value)}
              className={cn("h-8 rounded-full border px-3 text-xs font-semibold", mode === m.value ? "border-navy bg-navy text-white" : "border-line bg-white")}>{m.label}</button>
          ))}
        </div>
      </fieldset>
      <Field id="pay-note" label="Note (optional)" className="sm:col-span-3">
        <Input id="pay-note" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} className="h-9 bg-white" placeholder="e.g. UPI ref, cheque no." />
      </Field>
      <div className="flex items-end justify-end">
        <Button type="submit" disabled={pay.isPending}>{pay.isPending && <Loader2 className="animate-spin" aria-hidden />} Save payment</Button>
      </div>
      {error && <p role="alert" className="text-sm font-medium text-error sm:col-span-4">{error}</p>}
    </form>
  );
}

function StatementDialog({ kind, id, onClose }: { kind: PartyKind; id: number; onClose: () => void }) {
  const { isAdmin } = useSession();
  const qc = useQueryClient();
  const [confirmDelete, setConfirmDelete] = useState(false);
  const remove = useMutation({
    mutationFn: () => shopApi.deleteParty(kind, id),
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ["admin", "shop"] });
      toast.success(kind === "CUSTOMER" ? "Customer account deleted" : "Supplier deleted");
      setConfirmDelete(false);
      onClose();
    },
    onError: (e) => {
      setConfirmDelete(false);
      toast.error(applyServerErrors(e));
    },
  });
  const [page, setPage] = useState(0);
  const [paying, setPaying] = useState(false);
  const [editing, setEditing] = useState(false);
  const party = useQuery({ queryKey: ["admin", "shop", "party", kind, id], queryFn: () => shopApi.party(kind, id) });
  const statement = useQuery({
    queryKey: ["admin", "shop", "statement", kind, id, page],
    queryFn: () => shopApi.statement(kind, id, page, 15),
    placeholderData: keepPreviousData,
  });
  const p = party.data;
  const canPay = kind === "CUSTOMER" || isAdmin;

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{p?.name ?? "…"}</DialogTitle>
          <DialogDescription>
            {p ? [p.phone, p.gstin && `GSTIN ${p.gstin}`, p.stateCode && stateName(p.stateCode), p.address].filter(Boolean).join(" · ") || "No contact details" : "Loading…"}
          </DialogDescription>
        </DialogHeader>
        {p && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-surface px-4 py-3">
            <div>
              <p className="text-xs text-subtle">{p.balance >= 0 ? PARTY_WORDS[kind].owes : PARTY_WORDS[kind].advance}</p>
              <p className={cn("font-heading text-2xl font-extrabold tabular-nums", p.balance > 0 ? "text-amber-700" : p.balance < 0 ? "text-green-700" : "text-navy")}>{formatPrice(Math.abs(p.balance))}</p>
              {kind === "CUSTOMER" && p.creditLimit != null && p.balance > p.creditLimit && (
                <p className="text-xs font-semibold text-error">Above credit limit of {formatPrice(p.creditLimit)}</p>
              )}
            </div>
            <div className="flex gap-2">
              {isAdmin && (
                <Button variant="outline" onClick={() => setConfirmDelete(true)} aria-label={`Delete ${p.name}`}><Trash2 aria-hidden /> Delete</Button>
              )}
              <Button variant="outline" onClick={() => setEditing(true)}><Pencil aria-hidden /> Edit</Button>
              {canPay && <Button onClick={() => setPaying((v) => !v)}><IndianRupee aria-hidden /> {kind === "CUSTOMER" ? "Receive payment" : "Pay supplier"}</Button>}
            </div>
          </div>
        )}
        {paying && p && <PaymentForm kind={kind} party={p} onDone={() => setPaying(false)} />}
        <h3 className="text-sm font-bold text-navy">Statement</h3>
        <AdminTable head={["Date", "Entry", "Reference", kind === "CUSTOMER" ? "Debit (+)" : "Bill (+)", kind === "CUSTOMER" ? "Credit (−)" : "Paid (−)", "Balance"]} minWidth="40rem">
          {statement.isLoading ? (
            <TableMessage colSpan={6}>Loading…</TableMessage>
          ) : !statement.data?.content.length ? (
            <TableMessage colSpan={6}>No entries yet.</TableMessage>
          ) : (
            statement.data.content.map((e) => (
              <tr key={e.id}>
                <Td className="whitespace-nowrap">{formatDay(e.entryDate, true)}</Td>
                <Td>
                  <p className="font-medium">{ENTRY_LABEL[e.type] ?? e.type}{e.paymentMode && <span className="text-subtle"> · {e.paymentMode}</span>}</p>
                  {e.note && <p className="text-xs text-subtle">{e.note}</p>}
                </Td>
                <Td className="font-mono text-xs">
                  {e.referenceType === "BILL" && e.referenceId ? <Link href={`/admin/sales?bill=${e.referenceId}`} className="text-navy hover:underline">{e.referenceNumber}</Link> : e.referenceNumber ?? "—"}
                </Td>
                <Td className="tabular-nums">{e.amount > 0 ? formatPrice(e.amount) : ""}</Td>
                <Td className="tabular-nums">{e.amount < 0 ? formatPrice(-e.amount) : ""}</Td>
                <Td className="font-semibold tabular-nums">{formatPrice(e.balanceAfter)}</Td>
              </tr>
            ))
          )}
        </AdminTable>
        <Pagination page={page} totalPages={statement.data?.totalPages ?? 0} onPageChange={setPage} />
        {editing && p && <PartyFormDialog kind={kind} party={p} onClose={() => setEditing(false)} />}
        {p && (
          <ConfirmDialog
            open={confirmDelete}
            onOpenChange={setConfirmDelete}
            title={`Delete ${p.name}?`}
            description={p.balance !== 0
              ? `The balance of ${formatPrice(Math.abs(p.balance))} must be settled before this can be deleted.`
              : "If there are old bills or payments, they stay in your records; the account just disappears from lists and can't be used for new bills."}
            confirmLabel="Delete"
            destructive
            pending={remove.isPending}
            onConfirm={() => remove.mutate()}
          />
        )}
      </DialogContent>
    </Dialog>
  );
}

/** Full page: list of customer accounts or suppliers, with balances, statements and payments. */
export function PartyListPage({ kind }: { kind: PartyKind }) {
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [dueOnly, setDueOnly] = useState(false);
  const [sort, setSort] = useState<"name" | "balance">("balance");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [viewing, setViewing] = useState<number | null>(null);
  const { isAdmin } = useSession();

  const list = useQuery({
    queryKey: ["admin", "shop", "parties", kind, "list", search, dueOnly, sort, page],
    queryFn: () => shopApi.parties(kind, { search, dueOnly, sort, includeInactive: true, page, size: 20 }),
    placeholderData: keepPreviousData,
  });
  const summary = useQuery({ queryKey: ["admin", "shop", "accounts-summary"], queryFn: shopApi.accountsSummary, enabled: isAdmin });
  const s = summary.data;
  const isCustomer = kind === "CUSTOMER";

  return (
    <>
      <AdminPageHeader
        title={isCustomer ? "Customer accounts (udhaar)" : "Suppliers"}
        description={isCustomer
          ? "Customers who buy on credit. Every bill, return and payment shows in their statement, with the amount still due."
          : "Who you buy from, what you owe each of them, and every purchase and payment."}
        crumbs={[{ href: isCustomer ? "/admin/khata" : "/admin/suppliers", label: isCustomer ? "Customer accounts" : "Suppliers" }]}
        actions={<Button onClick={() => setCreating(true)}><Plus aria-hidden /> {isCustomer ? "New customer" : "New supplier"}</Button>}
      />

      {isAdmin && (
        <section className="mb-5 grid grid-cols-2 gap-3 md:grid-cols-3">
          <div className="rounded-xl border border-line bg-white p-4">
            <p className="text-xs text-subtle">{isCustomer ? "To collect from customers" : "To pay suppliers"}</p>
            <p className="mt-1 font-heading text-2xl font-extrabold text-amber-700 tabular-nums">{s ? formatPrice(isCustomer ? s.receivable : s.payable) : "…"}</p>
            <p className="text-xs text-subtle">{s ? `${isCustomer ? s.customersWithDues : s.suppliersWithDues} with dues` : ""}</p>
          </div>
          <div className="rounded-xl border border-line bg-white p-4">
            <p className="text-xs text-subtle">{isCustomer ? "Advances from customers" : "Advances paid to suppliers"}</p>
            <p className="mt-1 font-heading text-2xl font-extrabold text-green-700 tabular-nums">{s ? formatPrice(isCustomer ? s.customerAdvances : s.supplierAdvances) : "…"}</p>
          </div>
        </section>
      )}

      <div className="mb-3 flex flex-wrap items-center gap-3">
        <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
          <label htmlFor="party-search" className="sr-only">Search by name, phone or GSTIN</label>
          <Input id="party-search" placeholder="Name, phone or GSTIN" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-9 w-64 bg-white" />
          <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
        </form>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" checked={dueOnly} onChange={(e) => { setDueOnly(e.target.checked); setPage(0); }} /> Only with dues
        </label>
        <label className="flex items-center gap-2 text-sm">
          Sort
          <select className="h-9 rounded-lg border border-line bg-white px-2 text-sm" value={sort} onChange={(e) => { setSort(e.target.value as "name" | "balance"); setPage(0); }}>
            <option value="balance">Highest due first</option>
            <option value="name">Name</option>
          </select>
        </label>
      </div>

      <AdminTable head={["Name", "Phone", "GSTIN", "Balance", "Status", ""]}>
        {list.isLoading ? (
          <TableMessage colSpan={6}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={6}>Couldn&apos;t load.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={6}>{search || dueOnly ? "Nothing matches." : isCustomer ? "No customer accounts yet." : "No suppliers yet."}</TableMessage>
        ) : (
          list.data.content.map((p) => (
            <tr key={p.id} className={cn("hover:bg-surface/60", !p.active && "text-subtle")}>
              <Td className="font-medium">{p.name}</Td>
              <Td>{p.phone ?? "—"}</Td>
              <Td className="font-mono text-xs">{p.gstin ?? "—"}</Td>
              <Td className="tabular-nums"><BalanceText kind={kind} balance={p.balance} /></Td>
              <Td>{p.active ? (isCustomer && p.creditLimit != null && p.balance > p.creditLimit ? <StatusBadge label="Over limit" tone="danger" /> : <StatusBadge label="Active" tone="success" />) : <StatusBadge label="Inactive" tone="neutral" />}</Td>
              <Td className="text-right"><Button variant="ghost" size="sm" onClick={() => setViewing(p.id)}><Eye aria-hidden /> Statement</Button></Td>
            </tr>
          ))
        )}
      </AdminTable>
      <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} className="mt-4" />

      {creating && <PartyFormDialog kind={kind} onClose={() => setCreating(false)} onSaved={(p) => setViewing(p.id)} />}
      {viewing != null && <StatementDialog kind={kind} id={viewing} onClose={() => setViewing(null)} />}
    </>
  );
}
