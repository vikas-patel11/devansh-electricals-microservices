"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Loader2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { Textarea } from "@/components/ui/textarea";
import { shopApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { GST_STATES, GSTIN_PATTERN } from "@/lib/utils/gst";
import type { ShopSettings } from "@/types/api";

type Form = Record<Exclude<keyof ShopSettings, "gstReady">, string>;
const KEYS: (keyof Form)[] = ["legalName", "tradeName", "gstin", "addressLine1", "addressLine2", "city", "state", "stateCode", "pincode", "phone", "email", "invoicePrefix", "nonGstPrefix", "creditNotePrefix", "bankName", "bankAccountNumber", "bankIfsc", "upiId", "invoiceTerms"];

function toForm(s: ShopSettings): Form {
  return Object.fromEntries(KEYS.map((k) => [k, (s[k] as string | null) ?? ""])) as Form;
}

function SettingsForm({ initial }: { initial: ShopSettings }) {
  const qc = useQueryClient();
  const [f, setF] = useState<Form>(toForm(initial));
  const [error, setError] = useState<string | null>(null);
  const set = (k: keyof Form) => (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => setF((x) => ({ ...x, [k]: e.target.value }));
  const save = useMutation({
    mutationFn: () => shopApi.saveSettings(Object.fromEntries(KEYS.map((k) => [k, f[k].trim() || null])) as unknown as ShopSettings),
    onSuccess: (s) => {
      qc.setQueryData(["admin", "shop", "settings"], s);
      setF(toForm(s));
      toast.success("Shop details saved");
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  const submit = () => {
    const g = f.gstin.trim().toUpperCase();
    if (g && !GSTIN_PATTERN.test(g)) return setError("GSTIN should be 15 characters, e.g. 27ABCDE1234F1Z5");
    setError(null);
    save.mutate();
  };
  const section = "rounded-xl border border-line bg-white p-5";
  return (
    <form className="space-y-5" onSubmit={(e) => { e.preventDefault(); submit(); }}>
      {initial.gstReady ? (
        <p className="flex items-center gap-2 rounded-lg bg-green-50 px-3 py-2 text-sm text-green-800"><CheckCircle2 className="size-4" aria-hidden /> GST details are complete — bills print as tax invoices.</p>
      ) : (
        <p className="rounded-lg bg-amber-50 px-3 py-2 text-sm text-amber-800">Add your GSTIN and state to print proper GST tax invoices. Until then, bills print as a bill of supply.</p>
      )}
      <section className={section}>
        <h2 className="mb-3 text-base font-bold text-navy">Business</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="legalName" label="Legal name (as on GST registration)"><Input id="legalName" value={f.legalName} maxLength={160} onChange={set("legalName")} className="h-9" /></Field>
          <Field id="tradeName" label="Trade / shop name"><Input id="tradeName" value={f.tradeName} maxLength={160} onChange={set("tradeName")} className="h-9" /></Field>
          <Field id="gstin" label="GSTIN"><Input id="gstin" value={f.gstin} maxLength={15} onChange={(e) => setF((x) => ({ ...x, gstin: e.target.value.toUpperCase() }))} className="h-9 font-mono" /></Field>
          <Field id="stateCode" label="State" hint="Blank = taken from the GSTIN">
            <NativeSelect id="stateCode" value={f.stateCode} onChange={(e) => { const st = GST_STATES.find((s) => s.code === e.target.value); setF((x) => ({ ...x, stateCode: e.target.value, state: st?.name ?? x.state })); }}>
              <option value="">—</option>
              {GST_STATES.map((s) => <option key={s.code} value={s.code}>{s.code} · {s.name}</option>)}
            </NativeSelect>
          </Field>
          <Field id="addressLine1" label="Address line 1"><Input id="addressLine1" value={f.addressLine1} maxLength={200} onChange={set("addressLine1")} className="h-9" /></Field>
          <Field id="addressLine2" label="Address line 2"><Input id="addressLine2" value={f.addressLine2} maxLength={200} onChange={set("addressLine2")} className="h-9" /></Field>
          <Field id="city" label="City"><Input id="city" value={f.city} maxLength={80} onChange={set("city")} className="h-9" /></Field>
          <Field id="pincode" label="PIN code"><Input id="pincode" inputMode="numeric" value={f.pincode} maxLength={10} onChange={set("pincode")} className="h-9" /></Field>
          <Field id="phone" label="Phone"><Input id="phone" value={f.phone} maxLength={20} onChange={set("phone")} className="h-9" /></Field>
          <Field id="email" label="Email"><Input id="email" type="email" value={f.email} maxLength={120} onChange={set("email")} className="h-9" /></Field>
        </div>
      </section>
      <section className={section}>
        <h2 className="mb-3 text-base font-bold text-navy">Invoice numbering</h2>
        <p className="mb-3 text-xs text-subtle">Numbers restart every financial year (April–March), e.g. INV/26-27/00001. Changing the prefix applies to new bills only.</p>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="invoicePrefix" label="Invoice prefix"><Input id="invoicePrefix" value={f.invoicePrefix} maxLength={10} onChange={(e) => setF((x) => ({ ...x, invoicePrefix: e.target.value.toUpperCase() }))} className="h-9 font-mono" /></Field>
          <Field id="nonGstPrefix" label="Bill without GST prefix" hint="Kept separate so GST invoice numbers have no gaps"><Input id="nonGstPrefix" value={f.nonGstPrefix} maxLength={10} onChange={(e) => setF((x) => ({ ...x, nonGstPrefix: e.target.value.toUpperCase() }))} className="h-9 font-mono" /></Field>
          <Field id="creditNotePrefix" label="Credit note (return) prefix"><Input id="creditNotePrefix" value={f.creditNotePrefix} maxLength={10} onChange={(e) => setF((x) => ({ ...x, creditNotePrefix: e.target.value.toUpperCase() }))} className="h-9 font-mono" /></Field>
        </div>
      </section>
      <section className={section}>
        <h2 className="mb-3 text-base font-bold text-navy">Payment details & terms (printed on invoices)</h2>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field id="bankName" label="Bank name"><Input id="bankName" value={f.bankName} maxLength={120} onChange={set("bankName")} className="h-9" /></Field>
          <Field id="bankAccountNumber" label="Account number"><Input id="bankAccountNumber" value={f.bankAccountNumber} maxLength={40} onChange={set("bankAccountNumber")} className="h-9" /></Field>
          <Field id="bankIfsc" label="IFSC"><Input id="bankIfsc" value={f.bankIfsc} maxLength={20} onChange={(e) => setF((x) => ({ ...x, bankIfsc: e.target.value.toUpperCase() }))} className="h-9" /></Field>
          <Field id="upiId" label="UPI ID" hint="Also used for the payment QR code customers see at online checkout"><Input id="upiId" value={f.upiId} maxLength={60} onChange={set("upiId")} className="h-9" /></Field>
          <Field id="invoiceTerms" label="Terms / footer" className="sm:col-span-2"><Textarea id="invoiceTerms" rows={3} value={f.invoiceTerms} maxLength={1000} onChange={set("invoiceTerms")} placeholder="e.g. Goods once sold will be exchanged within 7 days with bill." /></Field>
        </div>
      </section>
      {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error">{error}</p>}
      <div className="flex justify-end">
        <Button type="submit" size="lg" disabled={save.isPending}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save shop details</Button>
      </div>
    </form>
  );
}

export default function ShopSettingsPage() {
  const q = useQuery({ queryKey: ["admin", "shop", "settings"], queryFn: shopApi.settings });
  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader title="Shop & GST details" description="Printed on every tax invoice and credit note." crumbs={[{ href: "/admin/shop-settings", label: "Shop & GST details" }]} />
      {q.isLoading ? <Skeleton className="h-96 rounded-xl" /> : q.data ? <SettingsForm key={JSON.stringify(q.data)} initial={q.data} /> : <p className="text-sm text-subtle">Couldn&apos;t load shop details.</p>}
    </RequireRole>
  );
}
