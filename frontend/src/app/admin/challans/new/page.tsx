"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2, Plus, Trash2 } from "lucide-react";
import { useRouter } from "next/navigation";
import { useMemo, useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { PartyPicker } from "@/components/admin/shop/party-picker";
import { itemTitle, VariantPicker } from "@/components/admin/shop/variant-picker";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { challanApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { todayIso } from "@/lib/utils/business-date";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { GST_STATES, GSTIN_PATTERN } from "@/lib/utils/gst";
import type { Inventory, Party, PartyKind } from "@/types/api";
import { PURPOSES, type ChallanDirection, type ChallanPurpose } from "@/types/challan";

interface Row {
  key: string;
  item: Inventory | null;
  description: string;
  hsn: string;
  unit: string;
  qty: string;
  rate: string;
  gst: string;
}

const UNITS = ["Pcs", "Nos", "Mtr", "Coil", "Box", "Set", "Pkt", "Kg", "Roll", "Pair"];
const toNum = (s: string) => (s.trim() === "" ? NaN : Number(s));
let seq = 0;
const nextKey = () => `r${++seq}`;

function Toggle({ checked, onChange, title, help }: { checked: boolean; onChange: (v: boolean) => void; title: string; help: string }) {
  return (
    <label className={cn("flex cursor-pointer items-start gap-2.5 rounded-lg border px-3 py-2.5 text-sm", checked ? "border-navy bg-navy/[0.04]" : "border-line bg-white")}>
      <input type="checkbox" className="mt-0.5 size-4 accent-[#102f59]" checked={checked} onChange={(e) => onChange(e.target.checked)} />
      <span>
        <span className="font-semibold text-ink">{title}</span>
        <span className="block text-xs text-subtle">{help}</span>
      </span>
    </label>
  );
}

// Rendered only once RequireRole has the session, so "today" is never read while prerendering.
export default function NewChallanPage() {
  return (
    <RequireRole roles={["ADMIN", "SELLER"]}>
      <NewChallan />
    </RequireRole>
  );
}

function NewChallan() {
  const router = useRouter();
  const qc = useQueryClient();
  const [direction, setDirection] = useState<ChallanDirection>("OUTWARD");
  const [purpose, setPurpose] = useState<ChallanPurpose>("SUPPLY");
  const [date, setDate] = useState(todayIso());
  const [partyKind, setPartyKind] = useState<PartyKind>("CUSTOMER");
  const [account, setAccount] = useState<Party | null>(null);
  const [party, setParty] = useState({ name: "", address: "", phone: "", gstin: "", state: "" });
  const [ref, setRef] = useState({ referenceNumber: "", vehicleNumber: "", transporterName: "", ewayBillNumber: "" });
  const [returnable, setReturnable] = useState(false);
  const [expectedReturn, setExpectedReturn] = useState("");
  const [affectsStock, setAffectsStock] = useState(true);
  const [showRates, setShowRates] = useState(true);
  const [withGst, setWithGst] = useState(false);
  const [notes, setNotes] = useState("");
  const [rows, setRows] = useState<Row[]>([]);
  const [error, setError] = useState<string | null>(null);

  const choosePurpose = (p: ChallanPurpose) => {
    setPurpose(p);
    setReturnable(PURPOSES[p].returnable);
    setShowRates(PURPOSES[p].showRates);
    if (p === "RETURN_TO_SUPPLIER") setPartyKind("SUPPLIER");
  };
  const chooseDirection = (d: ChallanDirection) => {
    setDirection(d);
    if (d === "INWARD") {
      setReturnable(false);
      setPartyKind("SUPPLIER");
    }
  };
  const pickAccount = (p: Party | null) => {
    setAccount(p);
    if (p) setParty({ name: p.name, address: p.address ?? "", phone: p.phone ?? "", gstin: p.gstin ?? "", state: p.stateCode ?? "" });
  };

  const addItem = (item: Inventory) =>
    setRows((rs) =>
      rs.some((r) => r.item?.variantId === item.variantId)
        ? rs.map((r) => (r.item?.variantId === item.variantId ? { ...r, qty: String((toNum(r.qty) || 0) + 1) } : r))
        : [...rs, { key: nextKey(), item, description: itemTitle(item), hsn: item.hsnCode ?? "", unit: "Pcs", qty: "1", rate: item.sellingPrice != null ? String(item.sellingPrice) : "", gst: String(item.gstPercentage ?? 18) }],
    );
  const addCustom = () => setRows((rs) => [...rs, { key: nextKey(), item: null, description: "", hsn: "", unit: "Pcs", qty: "1", rate: "", gst: "18" }]);
  const update = (key: string, patch: Partial<Row>) => setRows((rs) => rs.map((r) => (r.key === key ? { ...r, ...patch } : r)));

  const totals = useMemo(() => {
    let q = 0;
    let amount = 0;
    let gst = 0;
    for (const r of rows) {
      const qq = toNum(r.qty) || 0;
      const a = qq * (toNum(r.rate) || 0);
      q += qq;
      amount += a;
      if (withGst) gst += (a * (toNum(r.gst) || 0)) / 100;
    }
    return { q, amount, gst, total: amount + gst };
  }, [rows, withGst]);

  const save = useMutation({
    mutationFn: () =>
      challanApi.create({
        direction,
        purpose,
        challanDate: date,
        partyType: account ? partyKind : undefined,
        partyId: account?.id,
        partyName: party.name.trim() || undefined,
        partyAddress: party.address.trim() || undefined,
        partyPhone: party.phone.trim() || undefined,
        partyGstin: party.gstin.trim().toUpperCase() || undefined,
        partyStateCode: party.state || undefined,
        referenceNumber: ref.referenceNumber.trim() || undefined,
        vehicleNumber: ref.vehicleNumber.trim() || undefined,
        transporterName: ref.transporterName.trim() || undefined,
        ewayBillNumber: ref.ewayBillNumber.trim() || undefined,
        returnable,
        expectedReturnDate: returnable && expectedReturn ? expectedReturn : undefined,
        affectsStock,
        showRates,
        withGst,
        notes: notes.trim() || undefined,
        items: rows.map((r) => ({
          variantId: r.item?.variantId,
          description: r.description.trim() || undefined,
          hsnCode: r.hsn.trim() || undefined,
          unit: r.unit,
          quantity: toNum(r.qty),
          rate: r.rate.trim() ? toNum(r.rate) : 0,
          gstPercentage: withGst ? toNum(r.gst) : undefined,
        })),
      }),
    onSuccess: (c) => {
      qc.invalidateQueries({ queryKey: ["admin", "shop", "challans"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success(`Challan ${c.challanNumber} created`);
      router.push(`/admin/challans?open=${c.id}`);
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    if (!party.name.trim()) return setError("Enter the party name, or pick an account");
    if (party.gstin.trim() && !GSTIN_PATTERN.test(party.gstin.trim().toUpperCase())) return setError("GSTIN should be 15 characters");
    if (rows.length === 0) return setError("Add at least one item");
    for (const r of rows) {
      const q = toNum(r.qty);
      if (!r.description.trim()) return setError("Every item needs a description");
      if (!Number.isFinite(q) || q <= 0) return setError(`${r.description}: enter a quantity`);
      if (r.item && !Number.isInteger(q)) return setError(`${r.description}: stocked items must be whole numbers`);
      if (r.item && affectsStock && direction === "OUTWARD" && q > r.item.availableQuantity) return setError(`${r.description}: only ${r.item.availableQuantity} in stock`);
      if (r.rate.trim() && (!Number.isFinite(toNum(r.rate)) || toNum(r.rate) < 0)) return setError(`${r.description}: rate must be a number`);
      if (r.hsn.trim() && !/^[0-9]{4,8}$/.test(r.hsn.trim())) return setError(`${r.description}: HSN is 4 to 8 digits`);
    }
    if (ref.ewayBillNumber.trim() && !/^[0-9]{12}$/.test(ref.ewayBillNumber.trim())) return setError("E-way bill number is 12 digits");
    setError(null);
    save.mutate();
  };

  const section = "rounded-xl border border-line bg-white p-5";
  return (
    <>
      <AdminPageHeader
        title="New delivery challan"
        description="A document that goes with goods moved without (or before) a bill."
        crumbs={[{ href: "/admin/challans", label: "Challans" }, { href: "/admin/challans/new", label: "New" }]}
      />
      <div className="space-y-5">
        <section className={section}>
          <h2 className="mb-3 text-base font-bold text-navy">1. What kind of challan?</h2>
          <div className="mb-4 flex flex-wrap gap-2" role="group" aria-label="Direction">
            {([["OUTWARD", "Sending goods out"], ["INWARD", "Receiving goods (record a challan we got)"]] as const).map(([d, label]) => (
              <button key={d} type="button" aria-pressed={direction === d} onClick={() => chooseDirection(d)}
                className={cn("h-9 rounded-full border px-4 text-sm font-semibold", direction === d ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}>
                {label}
              </button>
            ))}
          </div>
          <div className="grid gap-2 sm:grid-cols-2 lg:grid-cols-3" role="radiogroup" aria-label="Purpose">
            {(Object.keys(PURPOSES) as ChallanPurpose[]).map((p) => (
              <button key={p} type="button" role="radio" aria-checked={purpose === p} onClick={() => choosePurpose(p)}
                className={cn("rounded-lg border p-3 text-left text-sm transition", purpose === p ? "border-navy bg-navy/[0.04] ring-1 ring-navy" : "border-line hover:border-navy/40")}>
                <span className="block font-semibold text-ink">{PURPOSES[p].label}</span>
                <span className="mt-0.5 block text-xs text-subtle">{PURPOSES[p].help}</span>
              </button>
            ))}
          </div>
        </section>

        <section className={section}>
          <h2 className="mb-3 text-base font-bold text-navy">2. {direction === "OUTWARD" ? "Sent to" : "Received from"}</h2>
          <div className="grid gap-3 sm:grid-cols-[12rem_1fr]">
            <Field id="party-kind" label="Account type">
              <NativeSelect id="party-kind" value={partyKind} onChange={(e) => { setPartyKind(e.target.value as PartyKind); setAccount(null); }}>
                <option value="CUSTOMER">Customer</option>
                <option value="SUPPLIER">Supplier</option>
              </NativeSelect>
            </Field>
            <Field id="party-acc" label="Pick an account (optional), or just type the details below">
              <PartyPicker key={partyKind} kind={partyKind} label="Party account" value={account} onChange={pickAccount} />
            </Field>
          </div>
          <div className="mt-3 grid gap-3 sm:grid-cols-2">
            <Field id="p-name" label="Party name"><Input id="p-name" value={party.name} maxLength={160} onChange={(e) => setParty((x) => ({ ...x, name: e.target.value }))} className="h-9" /></Field>
            <Field id="p-phone" label="Phone"><Input id="p-phone" value={party.phone} maxLength={20} onChange={(e) => setParty((x) => ({ ...x, phone: e.target.value }))} className="h-9" /></Field>
            <Field id="p-addr" label="Address" className="sm:col-span-2"><Input id="p-addr" value={party.address} maxLength={300} onChange={(e) => setParty((x) => ({ ...x, address: e.target.value }))} className="h-9" /></Field>
            <Field id="p-gstin" label="GSTIN (optional)"><Input id="p-gstin" value={party.gstin} maxLength={15} onChange={(e) => setParty((x) => ({ ...x, gstin: e.target.value.toUpperCase() }))} className="h-9 font-mono" /></Field>
            <Field id="p-state" label="State">
              <NativeSelect id="p-state" value={party.state} onChange={(e) => setParty((x) => ({ ...x, state: e.target.value }))}>
                <option value="">—</option>
                {GST_STATES.map((s) => <option key={s.code} value={s.code}>{s.code} · {s.name}</option>)}
              </NativeSelect>
            </Field>
          </div>
        </section>

        <section className={section}>
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-base font-bold text-navy">3. Items</h2>
            <Button type="button" variant="outline" size="sm" onClick={addCustom}><Plus aria-hidden /> Custom item</Button>
          </div>
          <VariantPicker onPick={addItem} placeholder="Add a stocked product: name, brand or SKU…" />
          <div className="mt-3 overflow-x-auto rounded-lg border border-line">
            <table className="w-full min-w-[52rem] text-sm">
              <thead className="bg-surface text-left text-xs text-subtle uppercase">
                <tr>
                  <th className="px-3 py-2 font-semibold">Description</th>
                  <th className="px-2 py-2 font-semibold">HSN</th>
                  <th className="px-2 py-2 font-semibold">Qty</th>
                  <th className="px-2 py-2 font-semibold">Unit</th>
                  <th className="px-2 py-2 font-semibold">Rate{withGst ? " (before GST)" : ""}</th>
                  {withGst && <th className="px-2 py-2 font-semibold">GST %</th>}
                  <th className="px-3 py-2 text-right font-semibold">Amount</th>
                  <th className="w-10" />
                </tr>
              </thead>
              <tbody className="divide-y divide-line">
                {rows.length === 0 ? (
                  <tr><td colSpan={withGst ? 8 : 7} className="px-3 py-8 text-center text-subtle">Search a product above, or add a custom item (e.g. a customer&apos;s motor sent for repair).</td></tr>
                ) : (
                  rows.map((r) => (
                    <tr key={r.key}>
                      <td className="px-3 py-2">
                        <Input aria-label="Description" value={r.description} maxLength={300} onChange={(e) => update(r.key, { description: e.target.value })} className="h-8" />
                        <p className="mt-0.5 text-xs text-subtle">{r.item ? `${r.item.sku} · ${r.item.availableQuantity} in stock` : "Custom item (no stock effect)"}</p>
                      </td>
                      <td className="px-2 py-2"><Input aria-label="HSN" inputMode="numeric" value={r.hsn} maxLength={8} onChange={(e) => update(r.key, { hsn: e.target.value })} className="h-8 w-20" /></td>
                      <td className="px-2 py-2"><Input aria-label="Quantity" inputMode="decimal" value={r.qty} onChange={(e) => update(r.key, { qty: e.target.value })} className="h-8 w-20" /></td>
                      <td className="px-2 py-2">
                        <select aria-label="Unit" value={r.unit} onChange={(e) => update(r.key, { unit: e.target.value })} className="h-8 rounded-lg border border-line bg-white px-2 text-sm">
                          {UNITS.map((u) => <option key={u}>{u}</option>)}
                        </select>
                      </td>
                      <td className="px-2 py-2"><Input aria-label="Rate" inputMode="decimal" value={r.rate} placeholder="0" onChange={(e) => update(r.key, { rate: e.target.value })} className="h-8 w-24" /></td>
                      {withGst && <td className="px-2 py-2"><Input aria-label="GST rate" inputMode="decimal" value={r.gst} onChange={(e) => update(r.key, { gst: e.target.value })} className="h-8 w-16" /></td>}
                      <td className="px-3 py-2 text-right tabular-nums">{formatPrice((toNum(r.qty) || 0) * (toNum(r.rate) || 0))}</td>
                      <td className="pr-2"><Button type="button" variant="ghost" size="icon-sm" aria-label={`Remove ${r.description || "item"}`} onClick={() => setRows((rs) => rs.filter((x) => x.key !== r.key))}><Trash2 aria-hidden /></Button></td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
          <p className="mt-2 text-right text-sm text-subtle">
            Total qty <strong className="text-ink tabular-nums">{totals.q}</strong> · Amount <strong className="text-ink tabular-nums">{formatPrice(totals.amount)}</strong>
            {withGst && <> + GST {formatPrice(totals.gst)} = <strong className="text-navy tabular-nums">{formatPrice(totals.total)}</strong></>}
          </p>
        </section>

        <section className={section}>
          <h2 className="mb-3 text-base font-bold text-navy">4. Options</h2>
          <div className="grid gap-2 sm:grid-cols-2">
            {direction === "OUTWARD" && (
              <Toggle checked={returnable} onChange={setReturnable} title="Returnable" help="Goods are expected back (repair, approval, demo). You can record what comes back." />
            )}
            <Toggle checked={affectsStock} onChange={setAffectsStock}
              title={direction === "OUTWARD" ? "Take stocked items off the shelf" : "Add stocked items to stock"}
              help="Only applies to stocked products, not custom items." />
            <Toggle checked={showRates} onChange={setShowRates} title="Show rates and amount on print" help="Turn off for repair, job work or transfer challans." />
            <Toggle checked={withGst} onChange={setWithGst} title="Include GST" help="Off by default. Turn on when GST applies on this movement." />
          </div>
          <div className="mt-3 grid gap-3 sm:grid-cols-3">
            <Field id="c-date" label="Challan date"><Input id="c-date" type="date" value={date} max={todayIso()} onChange={(e) => setDate(e.target.value || todayIso())} className="h-9" /></Field>
            {returnable && direction === "OUTWARD" && (
              <Field id="c-ret" label="Expected back by"><Input id="c-ret" type="date" value={expectedReturn} min={date} onChange={(e) => setExpectedReturn(e.target.value)} className="h-9" /></Field>
            )}
          </div>
        </section>

        <section className={section}>
          <h2 className="mb-3 text-base font-bold text-navy">5. Transport & reference (optional)</h2>
          <div className="grid gap-3 sm:grid-cols-4">
            <Field id="c-ref" label={direction === "INWARD" ? "Their challan / invoice no." : "Reference / PO no."}><Input id="c-ref" value={ref.referenceNumber} maxLength={60} onChange={(e) => setRef((x) => ({ ...x, referenceNumber: e.target.value }))} className="h-9" /></Field>
            <Field id="c-veh" label="Vehicle no."><Input id="c-veh" value={ref.vehicleNumber} maxLength={20} onChange={(e) => setRef((x) => ({ ...x, vehicleNumber: e.target.value.toUpperCase() }))} className="h-9" placeholder="UP65 AB 1234" /></Field>
            <Field id="c-tr" label="Transporter / delivered by"><Input id="c-tr" value={ref.transporterName} maxLength={120} onChange={(e) => setRef((x) => ({ ...x, transporterName: e.target.value }))} className="h-9" /></Field>
            <Field id="c-ewb" label="E-way bill no."><Input id="c-ewb" inputMode="numeric" value={ref.ewayBillNumber} maxLength={12} onChange={(e) => setRef((x) => ({ ...x, ewayBillNumber: e.target.value }))} className="h-9" /></Field>
          </div>
          <Field id="c-notes" label="Notes (printed)" className="mt-3">
            <Textarea id="c-notes" rows={2} value={notes} maxLength={500} onChange={(e) => setNotes(e.target.value)} placeholder="e.g. Motor sent for rewinding; return within 7 days." />
          </Field>
        </section>

        {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error">{error}</p>}
        <div className="flex justify-end gap-2">
          <Button variant="outline" onClick={() => router.push("/admin/challans")}>Cancel</Button>
          <Button variant="cta" size="lg" disabled={save.isPending} onClick={submit}>{save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save challan</Button>
        </div>
      </div>
    </>
  );
}
