"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { ArrowDown, ArrowUp, Download, Plus, Trash2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { DateInput, FormError, RK, useInvalidateRentals, useServerErrors } from "@/components/admin/rental/shared";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { rentalApi } from "@/lib/api/rental";
import type { ElectricityBill, ElectricityHistory, ElectricityHistoryInput, RentalUnit } from "@/types/rental";

type Bill = { existing: ElectricityBill } | { file: File };
type Entry = { entryId: string; accountNumber: string; previousName: string; newName: string; changedOn: string; provider: string; providerChoice?: string; bills: Bill[] };

const PROVIDERS = [
  { value: "Adani Electricity", label: "Adani Electricity (Mumbai)" },
  { value: "Tata Power", label: "Tata Power" },
  { value: "BEST", label: "BEST" },
  { value: "Reliance Energy", label: "Reliance Energy (historical)" },
  { value: "BSES", label: "BSES (historical)" },
];
const OTHER_PROVIDER = "__other__";

function readBill(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      if (typeof reader.result !== "string" || !reader.result.includes(",")) reject(new Error("Could not read the selected bill."));
      else resolve(reader.result.slice(reader.result.indexOf(",") + 1));
    };
    reader.onerror = () => reject(new Error("Could not read the selected bill."));
    reader.readAsDataURL(file);
  });
}

function Editor({ unit, initial, onClose }: { unit: RentalUnit; initial: ElectricityHistory; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const [version] = useState(initial.version);
  const [entries, setEntries] = useState<Entry[]>(() => initial.entries.map((entry) => ({
    accountNumber: entry.accountNumber, previousName: entry.previousName ?? "", newName: entry.newName ?? "",
    changedOn: entry.changedOn ?? "", provider: entry.provider ?? "", entryId: entry.entryId ?? crypto.randomUUID(),
    bills: (entry.bills ?? []).map((existing) => ({ existing })),
  })));
  const save = useMutation({
    mutationFn: async () => {
      const payload: ElectricityHistoryInput[] = await Promise.all(entries.map(async (entry) => ({
        accountNumber: entry.accountNumber.trim(), previousName: entry.previousName.trim() || null,
        newName: entry.newName.trim() || null, changedOn: entry.changedOn || null, provider: entry.provider.trim() || null,
        entryId: entry.entryId,
        bills: await Promise.all(entry.bills.map(async (bill) => "existing" in bill ? { id: bill.existing.id } : {
          fileName: bill.file.name, contentType: bill.file.type, data: await readBill(bill.file),
        })),
      })));
      return rentalApi.updateElectricityHistory(unit.id, version, payload, Boolean(initial.billUploads));
    },
    onSuccess: () => { invalidate(); toast.success("Electricity history saved"); onClose(); },
    onError: err.handle,
  });
  const change = (index: number, patch: Partial<Entry>) => setEntries((current) => current.map((entry, i) => i === index ? { ...entry, ...patch } : entry));
  const move = (index: number, offset: number) => setEntries((current) => {
    const next = [...current];
    const target = index + offset;
    if (target < 0 || target >= next.length) return current;
    [next[index], next[target]] = [next[target], next[index]];
    return next;
  });
  const addBills = (index: number, files: File[]) => {
    const types = ["application/pdf", "image/jpeg", "image/png", "image/webp"];
    if (files.some((file) => !types.includes(file.type) || file.size === 0 || file.size > 5 * 1024 * 1024 || file.name.length > 160)) {
      toast.error("Choose PDF, JPG, PNG or WebP files up to 5 MB each.");
      return;
    }
    const allBills = entries.flatMap((entry) => entry.bills);
    const currentSize = allBills.reduce((sum, bill) => sum + ("existing" in bill ? bill.existing.size : bill.file.size), 0);
    if (entries[index].bills.length + files.length > 20 || allBills.length + files.length > 100 ||
        currentSize + files.reduce((sum, file) => sum + file.size, 0) > 25 * 1024 * 1024) {
      toast.error("Limit: 20 bills per entry, 100 bills and 25 MB per unit.");
      return;
    }
    change(index, { bills: [...entries[index].bills, ...files.map((file) => ({ file }))] });
  };
  const download = async (bill: ElectricityBill) => {
    try {
      const blob = await rentalApi.downloadElectricityBill(unit.id, bill.id);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = bill.fileName;
      link.click();
      window.setTimeout(() => URL.revokeObjectURL(url), 1000);
    } catch (error) {
      toast.error(error instanceof Error ? error.message : "Could not download the bill.");
    }
  };
  return (
    <form className="space-y-4" onSubmit={(event) => { event.preventDefault(); err.clear(); save.mutate(); }}>
      {entries.length === 0 && <p className="text-sm text-subtle">No electricity history recorded for this unit.</p>}
      {entries.map((entry, index) => (
        <fieldset key={entry.entryId} className="grid gap-3 rounded-xl border border-line p-3 sm:grid-cols-3">
          <legend className="px-1 text-sm font-bold text-navy">Entry {index + 1}</legend>
          <Field id={`electricity-account-${index}`} label="CA / account number" error={err.fieldErrors[`entries[${index}].accountNumber`]}>
            <Input id={`electricity-account-${index}`} value={entry.accountNumber} onChange={(e) => change(index, { accountNumber: e.target.value })} maxLength={60} required />
          </Field>
          <Field id={`electricity-old-name-${index}`} label="Previous name (if changed)">
            <Input id={`electricity-old-name-${index}`} value={entry.previousName} onChange={(e) => change(index, { previousName: e.target.value })} maxLength={160} />
          </Field>
          <Field id={`electricity-new-name-${index}`} label="Name on connection">
            <Input id={`electricity-new-name-${index}`} value={entry.newName} onChange={(e) => change(index, { newName: e.target.value })} maxLength={160} />
          </Field>
          <Field id={`electricity-date-${index}`} label="Changed on (if known)">
            <DateInput id={`electricity-date-${index}`} value={entry.changedOn} onChange={(e) => change(index, { changedOn: e.target.value })} />
          </Field>
          <div className="space-y-2">
            <Field id={`electricity-provider-${index}`} label="Provider (optional)">
              <NativeSelect id={`electricity-provider-${index}`}
                value={entry.providerChoice ?? (entry.provider ? (PROVIDERS.some((p) => p.value === entry.provider) ? entry.provider : OTHER_PROVIDER) : "")}
                onChange={(e) => change(index, { providerChoice: e.target.value, provider: e.target.value === OTHER_PROVIDER ? "" : e.target.value })}>
                <option value="">Not known / not recorded</option>
                {PROVIDERS.map((provider) => <option key={provider.value} value={provider.value}>{provider.label}</option>)}
                <option value={OTHER_PROVIDER}>Other (enter name)</option>
              </NativeSelect>
            </Field>
            {(entry.providerChoice ?? (entry.provider && !PROVIDERS.some((p) => p.value === entry.provider) ? OTHER_PROVIDER : "")) === OTHER_PROVIDER && (
              <Field id={`electricity-other-provider-${index}`} label="Other provider name">
                <Input id={`electricity-other-provider-${index}`} value={entry.provider} onChange={(e) => change(index, { provider: e.target.value })}
                  maxLength={120} required />
              </Field>
            )}
          </div>
          <div className="flex items-end gap-1">
            <Button type="button" variant="outline" size="icon-sm" onClick={() => move(index, -1)} disabled={index === 0} aria-label={`Move entry ${index + 1} up`}><ArrowUp aria-hidden /></Button>
            <Button type="button" variant="outline" size="icon-sm" onClick={() => move(index, 1)} disabled={index === entries.length - 1} aria-label={`Move entry ${index + 1} down`}><ArrowDown aria-hidden /></Button>
            <Button type="button" variant="ghost" size="icon-sm" onClick={() => setEntries((current) => current.filter((_, i) => i !== index))} aria-label={`Remove entry ${index + 1}`}><Trash2 aria-hidden /></Button>
          </div>
          <div className="space-y-2 sm:col-span-3">
            <label htmlFor={`electricity-bill-${entry.entryId}`} className="block text-sm font-medium">Electricity bills (PDF or photo)</label>
            <Input id={`electricity-bill-${entry.entryId}`} type="file" accept=".pdf,.jpg,.jpeg,.png,.webp" multiple
              disabled={!initial.billUploads} onChange={(event) => {
                addBills(index, Array.from(event.target.files ?? []));
                event.target.value = "";
              }} />
            <p className="text-xs text-subtle">Up to 5 MB per file, 25 MB per unit. Removing an entry also removes its bills when saved.</p>
            {entry.bills.map((bill, billIndex) => (
              <div key={"existing" in bill ? bill.existing.id : `${bill.file.name}-${billIndex}`} className="flex items-center gap-2 text-sm">
                <span className="min-w-0 flex-1 truncate">{"existing" in bill ? bill.existing.fileName : `${bill.file.name} (not saved)`}</span>
                {"existing" in bill && <Button type="button" variant="ghost" size="icon-sm" onClick={() => download(bill.existing)} aria-label={`Download ${bill.existing.fileName}`}><Download aria-hidden /></Button>}
                <Button type="button" variant="ghost" size="icon-sm" onClick={() => change(index, { bills: entry.bills.filter((_, i) => i !== billIndex) })} aria-label={`Remove ${"existing" in bill ? bill.existing.fileName : bill.file.name}`}><Trash2 aria-hidden /></Button>
              </div>
            ))}
          </div>
        </fieldset>
      ))}
      {!initial.billUploads && <p role="status" className="text-sm text-error">Bill upload requires the updated Rental Service.</p>}
      <Button type="button" variant="outline" disabled={entries.length >= 100} onClick={() => setEntries((current) => [...current, { entryId: crypto.randomUUID(), accountNumber: "", previousName: "", newName: "", changedOn: "", provider: "", bills: [] }])}>
        <Plus aria-hidden /> Add entry
      </Button>
      {Object.values(err.fieldErrors).length > 0 && <FormError message={Object.values(err.fieldErrors).join(" ")} />}
      <FormError message={err.formError} />
      <div className="flex justify-end gap-2">
        <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
        <Button type="submit" disabled={save.isPending}>Save history</Button>
      </div>
    </form>
  );
}

export function ElectricityHistoryDialog({ unit, onClose }: { unit: RentalUnit; onClose: () => void }) {
  const history = useQuery({ queryKey: [...RK, "unit", unit.id, "electricity-history"], queryFn: () => rentalApi.electricityHistory(unit.id) });
  return (
    <Dialog open onOpenChange={(open) => { if (!open) onClose(); }}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle>Electricity history — {unit.unitNumber}</DialogTitle>
          <DialogDescription>Enter the first connection holder under &quot;Name on connection&quot; and leave &quot;Previous name&quot; blank. For later name changes, add entries in order from old to new. Leave unknown dates or names blank. History stays with the unit, not the tenant.</DialogDescription>
        </DialogHeader>
        {history.isPending ? <p role="status">Loading electricity history…</p>
          : history.isError ? <ErrorState description="Could not load electricity history. Check that the Rental Service is updated and running." action={<Button onClick={() => history.refetch()}>Try again</Button>} />
            : <Editor unit={unit} initial={history.data} onClose={onClose} />}
      </DialogContent>
    </Dialog>
  );
}
