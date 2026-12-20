"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { GST_STATES, GSTIN_PATTERN } from "@/lib/utils/gst";
import type { Party, PartyInput, PartyKind } from "@/types/api";

export const PARTY_WORDS: Record<PartyKind, { one: string; owes: string; advance: string }> = {
  CUSTOMER: { one: "customer", owes: "Customer owes you", advance: "Advance paid by customer" },
  SUPPLIER: { one: "supplier", owes: "You owe the supplier", advance: "Advance paid to supplier" },
};

/** Create or edit a customer account (udhaar / khata) or a supplier. */
export function PartyFormDialog({
  kind,
  party,
  initialName,
  onClose,
  onSaved,
}: {
  kind: PartyKind;
  party?: Party | null;
  initialName?: string;
  onClose: () => void;
  onSaved?: (p: Party) => void;
}) {
  const qc = useQueryClient();
  const editing = Boolean(party);
  const [f, setF] = useState({
    name: party?.name ?? initialName ?? "",
    phone: party?.phone ?? "",
    email: party?.email ?? "",
    gstin: party?.gstin ?? "",
    address: party?.address ?? "",
    stateCode: party?.stateCode ?? "",
    creditLimit: party?.creditLimit != null ? String(party.creditLimit) : "",
    openingBalance: "",
    note: party?.note ?? "",
    active: party?.active ?? true,
  });
  const [error, setError] = useState<string | null>(null);
  const set = (k: keyof typeof f, v: string | boolean) => setF((x) => ({ ...x, [k]: v }));

  const save = useMutation({
    mutationFn: () => {
      const input: PartyInput = {
        name: f.name.trim(),
        phone: f.phone.trim() || undefined,
        email: f.email.trim() || undefined,
        gstin: f.gstin.trim().toUpperCase() || undefined,
        address: f.address.trim() || undefined,
        stateCode: f.stateCode || undefined,
        creditLimit: f.creditLimit.trim() ? Number(f.creditLimit) : undefined,
        openingBalance: !editing && f.openingBalance.trim() ? Number(f.openingBalance) : undefined,
        note: f.note.trim() || undefined,
        active: editing ? f.active : undefined,
      };
      return editing ? shopApi.updateParty(kind, party!.id, input) : shopApi.createParty(kind, input);
    },
    onSuccess: (p) => {
      qc.invalidateQueries({ queryKey: ["admin", "shop", "parties"] });
      qc.invalidateQueries({ queryKey: ["admin", "shop", "party", kind, p.id] });
      toast.success(editing ? "Saved" : `${kind === "CUSTOMER" ? "Customer account" : "Supplier"} added`);
      onSaved?.(p);
      onClose();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    if (!f.name.trim()) return setError("Enter a name");
    if (f.gstin.trim() && !GSTIN_PATTERN.test(f.gstin.trim().toUpperCase())) return setError("GSTIN should be 15 characters, e.g. 27ABCDE1234F1Z5");
    if (f.openingBalance.trim() && !Number.isFinite(Number(f.openingBalance))) return setError("Opening balance must be a number");
    setError(null);
    save.mutate();
  };

  const words = PARTY_WORDS[kind];
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-lg">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{editing ? `Edit ${words.one}` : kind === "CUSTOMER" ? "New customer account" : "New supplier"}</DialogTitle>
          <DialogDescription>
            {kind === "CUSTOMER" ? "Bills on this account show up in the customer's statement, and unpaid amounts are tracked as udhaar." : "Purchases from this supplier and payments to them are tracked in their statement."}
          </DialogDescription>
        </DialogHeader>
        <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); submit(); }}>
          <Field id="p-name" label="Name" className="sm:col-span-2">
            <Input id="p-name" value={f.name} maxLength={160} onChange={(e) => set("name", e.target.value)} autoFocus className="h-9" />
          </Field>
          <Field id="p-phone" label="Phone">
            <Input id="p-phone" inputMode="tel" value={f.phone} maxLength={20} onChange={(e) => set("phone", e.target.value)} className="h-9" />
          </Field>
          <Field id="p-email" label="Email">
            <Input id="p-email" type="email" value={f.email} maxLength={120} onChange={(e) => set("email", e.target.value)} className="h-9" />
          </Field>
          <Field id="p-gstin" label="GSTIN (optional)" hint="For B2B tax invoices">
            <Input id="p-gstin" value={f.gstin} maxLength={15} onChange={(e) => set("gstin", e.target.value.toUpperCase())} className="h-9 font-mono" />
          </Field>
          <Field id="p-state" label="State" hint="Blank = taken from the GSTIN">
            <NativeSelect id="p-state" value={f.stateCode} onChange={(e) => set("stateCode", e.target.value)}>
              <option value="">—</option>
              {GST_STATES.map((s) => <option key={s.code} value={s.code}>{s.code} · {s.name}</option>)}
            </NativeSelect>
          </Field>
          <Field id="p-address" label="Address" className="sm:col-span-2">
            <Input id="p-address" value={f.address} maxLength={300} onChange={(e) => set("address", e.target.value)} className="h-9" />
          </Field>
          {kind === "CUSTOMER" && (
            <Field id="p-limit" label="Credit limit (optional)" hint="Warns when udhaar goes above this">
              <Input id="p-limit" inputMode="decimal" value={f.creditLimit} onChange={(e) => set("creditLimit", e.target.value)} className="h-9" />
            </Field>
          )}
          {!editing && (
            <Field id="p-open" label="Opening balance (optional)" hint={kind === "CUSTOMER" ? "Udhaar already pending from before" : "Already owed to them from before"}>
              <Input id="p-open" inputMode="decimal" value={f.openingBalance} onChange={(e) => set("openingBalance", e.target.value)} className="h-9" />
            </Field>
          )}
          <Field id="p-note" label="Note" className="sm:col-span-2">
            <Input id="p-note" value={f.note} maxLength={255} onChange={(e) => set("note", e.target.value)} className="h-9" />
          </Field>
          {editing && (
            <label className="flex items-center gap-2 text-sm sm:col-span-2">
              <input type="checkbox" checked={f.active} onChange={(e) => set("active", e.target.checked)} /> Active (inactive accounts can&apos;t be used for new bills)
            </label>
          )}
          {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error sm:col-span-2">{error}</p>}
          <div className="flex justify-end gap-2 sm:col-span-2">
            <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
            <Button type="submit" disabled={save.isPending}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save</Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
