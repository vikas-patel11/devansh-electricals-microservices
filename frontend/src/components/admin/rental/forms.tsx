"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { useRef, useState, type ReactNode } from "react";
import { toast } from "sonner";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { rentalApi } from "@/lib/api/rental";
import { addDays, monthsBetween, startOfMonth, todayIso } from "@/lib/utils/business-date";
import { canRecordCurrentCycle, DOCUMENT_TYPES, PAYMENT_MODES, UNIT_TYPES, historicalPaymentAmounts, monthLabel, num, rentCycleBounds, rentCycleMonth } from "@/lib/utils/rental";
import type {
  DocumentType,
  Lease,
  LeaseInput,
  PropertyCategory,
  RentalProperty,
  RentalUnit,
  RentPaymentMode,
  RentDueTiming,
  Tenant,
  TenantDocument,
  UnitType,
} from "@/types/rental";
import { DateInput, day, FormError, Pills, RK, useInvalidateRentals, useServerErrors } from "./shared";

function FormDialog({ title, description, wide, onClose, children }: { title: string; description?: string; wide?: boolean; onClose: () => void; children: ReactNode }) {
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className={wide ? "max-h-[92vh] overflow-y-auto sm:max-w-3xl" : "max-h-[92vh] overflow-y-auto sm:max-w-lg"}>
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{title}</DialogTitle>
          {description && <DialogDescription>{description}</DialogDescription>}
        </DialogHeader>
        {children}
      </DialogContent>
    </Dialog>
  );
}

function Actions({ pending, disabled = false, label, onClose }: { pending: boolean; disabled?: boolean; label: string; onClose: () => void }) {
  return (
    <div className="flex justify-end gap-2 sm:col-span-full">
      <Button type="button" variant="outline" onClick={onClose}>Cancel</Button>
      <Button type="submit" disabled={pending || disabled}>{pending && <Loader2 className="animate-spin" aria-hidden />} {label}</Button>
    </div>
  );
}

const opt = (s: string) => (s.trim() === "" ? undefined : s.trim());

/** Inclusive agreement end date: start + selected months − one day. */
const endAfterMonths = (start: string, months: number) => {
  const [year, month, day] = start.split("-").map(Number);
  if (!year || !month || !day || !Number.isInteger(months) || months < 1) return "";
  const end = new Date(year, month - 1 + months, day - 1);
  return `${end.getFullYear()}-${String(end.getMonth() + 1).padStart(2, "0")}-${String(end.getDate()).padStart(2, "0")}`;
};

// ─────────────────────────────────────────────── property

export function PropertyFormDialog({ property, onClose }: { property?: RentalProperty; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const [f, setF] = useState({
    name: property?.name ?? "",
    category: (property?.category ?? "COMMERCIAL") as PropertyCategory,
    addressLine1: property?.addressLine1 ?? "",
    addressLine2: property?.addressLine2 ?? "",
    city: property?.city ?? "",
    state: property?.state ?? "",
    pincode: property?.pincode ?? "",
    notes: property?.notes ?? "",
    active: property?.active ?? true,
  });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const save = useMutation({
    mutationFn: () => {
      const body = { ...f, name: f.name.trim(), addressLine1: opt(f.addressLine1), addressLine2: opt(f.addressLine2), city: opt(f.city), state: opt(f.state), pincode: opt(f.pincode), notes: opt(f.notes) };
      return property ? rentalApi.updateProperty(property.id, body) : rentalApi.createProperty(body);
    },
    onSuccess: () => {
      invalidate();
      toast.success(property ? "Property updated" : "Property added");
      onClose();
    },
    onError: err.handle,
  });
  return (
    <FormDialog title={property ? "Edit property" : "Add property"} description="A building or complex, e.g. a row of galas or a shopping complex." onClose={onClose}>
      <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); err.clear(); save.mutate(); }}>
        <Field id="p-name" label="Name" className="sm:col-span-2" error={err.fieldErrors.name}>
          <Input id="p-name" value={f.name} onChange={set("name")} required maxLength={150} autoFocus />
        </Field>
        <fieldset className="sm:col-span-2">
          <legend className="mb-1.5 text-sm font-medium">Type</legend>
          <Pills label="Property type" value={f.category} onChange={(category) => setF({ ...f, category })}
            options={[{ value: "COMMERCIAL", label: "Commercial (gala / shop)" }, { value: "RESIDENTIAL", label: "Residential" }]} />
        </fieldset>
        <Field id="p-a1" label="Address" className="sm:col-span-2"><Input id="p-a1" value={f.addressLine1} onChange={set("addressLine1")} maxLength={255} /></Field>
        <Field id="p-a2" label="Area / landmark" className="sm:col-span-2"><Input id="p-a2" value={f.addressLine2} onChange={set("addressLine2")} maxLength={255} /></Field>
        <Field id="p-city" label="City"><Input id="p-city" value={f.city} onChange={set("city")} maxLength={120} /></Field>
        <Field id="p-state" label="State"><Input id="p-state" value={f.state} onChange={set("state")} maxLength={80} /></Field>
        <Field id="p-pin" label="Pincode" error={err.fieldErrors.pincode}><Input id="p-pin" inputMode="numeric" value={f.pincode} onChange={set("pincode")} maxLength={6} /></Field>
        {property && (
          <label className="flex items-center gap-2 self-end pb-2 text-sm">
            <input type="checkbox" className="size-4 accent-navy" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} /> Active
          </label>
        )}
        <Field id="p-notes" label="Notes" className="sm:col-span-2"><Textarea id="p-notes" value={f.notes} onChange={set("notes")} maxLength={500} /></Field>
        <div className="sm:col-span-2"><FormError message={err.formError} /></div>
        <Actions pending={save.isPending} label={property ? "Save" : "Add property"} onClose={onClose} />
      </form>
    </FormDialog>
  );
}

// ─────────────────────────────────────────────── unit

export function UnitFormDialog({ unit, properties, defaultPropertyId, onClose }: { unit?: RentalUnit; properties: RentalProperty[]; defaultPropertyId?: number; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const capabilities = useQuery({ queryKey: [...RK, "unit-capabilities"], queryFn: rentalApi.unitCapabilities, retry: false });
  const [f, setF] = useState({
    propertyId: String(unit?.propertyId ?? defaultPropertyId ?? properties.find((p) => p.active)?.id ?? ""),
    unitNumber: unit?.unitNumber ?? "",
    unitType: (unit?.unitType ?? "GALA") as UnitType,
    floor: unit?.floor ?? "",
    areaSqFt: unit?.areaSqFt != null ? String(unit.areaSqFt) : "",
    expectedRent: unit?.expectedRent != null ? String(unit.expectedRent) : "",
    notes: unit?.notes ?? "",
    active: unit?.active ?? true,
    ownerOccupied: unit?.status === "OWNER_OCCUPIED",
  });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const save = useMutation({
    mutationFn: () => {
      const body = { propertyId: Number(f.propertyId), unitNumber: f.unitNumber.trim(), unitType: f.unitType, floor: opt(f.floor), areaSqFt: num(f.areaSqFt) ?? null, expectedRent: num(f.expectedRent) ?? null, notes: opt(f.notes), active: f.active, ownerOccupied: f.ownerOccupied };
      return unit ? rentalApi.updateUnit(unit.id, body) : rentalApi.createUnit(body);
    },
    onSuccess: () => {
      invalidate();
      toast.success(unit ? "Unit updated" : "Unit added");
      onClose();
    },
    onError: err.handle,
  });
  return (
    <FormDialog title={unit ? `Edit ${unit.unitNumber}` : "Add unit"} description="Add a rental unit or a room used by the owner." onClose={onClose}>
      <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); if ((f.ownerOccupied || unit?.status === "OWNER_OCCUPIED") && !capabilities.data?.ownerOccupied) return; err.clear(); save.mutate(); }}>
        <Field id="u-prop" label="Property" className="sm:col-span-2" error={err.fieldErrors.propertyId}>
          <NativeSelect id="u-prop" value={f.propertyId} onChange={set("propertyId")} required>
            <option value="">Choose…</option>
            {properties.filter((p) => p.active || String(p.id) === f.propertyId).map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
          </NativeSelect>
        </Field>
        <Field id="u-no" label="Unit / gala no." error={err.fieldErrors.unitNumber}>
          <Input id="u-no" value={f.unitNumber} onChange={set("unitNumber")} required maxLength={60} placeholder="e.g. G-12" autoFocus />
        </Field>
        <Field id="u-type" label="Type">
          <NativeSelect id="u-type" value={f.unitType} onChange={(e) => setF({ ...f, unitType: e.target.value as UnitType })}>
            {UNIT_TYPES.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
          </NativeSelect>
        </Field>
        <Field id="u-floor" label="Floor"><Input id="u-floor" value={f.floor} onChange={set("floor")} maxLength={60} /></Field>
        <Field id="u-area" label="Area (sq ft)" error={err.fieldErrors.areaSqFt}><Input id="u-area" inputMode="decimal" value={f.areaSqFt} onChange={set("areaSqFt")} /></Field>
        <Field id="u-rent" label="Asking rent / month (₹)" hint="Shown while vacant; the lease holds the agreed rent." error={err.fieldErrors.expectedRent}>
          <Input id="u-rent" inputMode="decimal" value={f.expectedRent} onChange={set("expectedRent")} />
        </Field>
        <label className="flex items-center gap-2 self-end pb-2 text-sm">
          <input type="checkbox" className="size-4 accent-navy" checked={f.ownerOccupied} disabled={!!unit?.currentLease || !capabilities.data?.ownerOccupied} onChange={(e) => setF({ ...f, ownerOccupied: e.target.checked })} />
          Owner use (excluded from rental occupancy)
        </label>
        {!capabilities.data?.ownerOccupied && <div role="status" className="text-sm text-error sm:col-span-2">
          {capabilities.isPending ? "Checking owner-use support..." : <>Owner-use support could not be verified. Update the Rental Service and check its connection. <Button type="button" variant="outline" onClick={() => capabilities.refetch()}>Retry</Button></>}
        </div>}
        {unit && (
          <label className="flex items-center gap-2 self-end pb-2 text-sm">
            <input type="checkbox" className="size-4 accent-navy" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} /> Active
          </label>
        )}
        <Field id="u-notes" label="Notes" className="sm:col-span-2"><Textarea id="u-notes" value={f.notes} onChange={set("notes")} maxLength={500} /></Field>
        <div className="sm:col-span-2"><FormError message={err.formError} /></div>
        <Actions pending={save.isPending} disabled={(f.ownerOccupied || unit?.status === "OWNER_OCCUPIED") && !capabilities.data?.ownerOccupied} label={unit ? "Save" : "Add unit"} onClose={onClose} />
      </form>
    </FormDialog>
  );
}

// ─────────────────────────────────────────────── tenant

export function TenantFormDialog({ tenant, onClose, onSaved }: { tenant?: Tenant; onClose: () => void; onSaved?: (t: Tenant) => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const [f, setF] = useState({
    name: tenant?.name ?? "",
    contactPerson: tenant?.contactPerson ?? "",
    phone: tenant?.phone ?? "",
    alternatePhone: tenant?.alternatePhone ?? "",
    email: tenant?.email ?? "",
    pan: tenant?.pan ?? "",
    gstin: tenant?.gstin ?? "",
    address: tenant?.address ?? "",
    notes: tenant?.notes ?? "",
    active: tenant?.active ?? true,
  });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const save = useMutation({
    mutationFn: () => {
      const body = { name: f.name.trim(), contactPerson: opt(f.contactPerson), phone: opt(f.phone), alternatePhone: opt(f.alternatePhone), email: opt(f.email), pan: opt(f.pan), gstin: opt(f.gstin), address: opt(f.address), notes: opt(f.notes), active: f.active };
      return tenant ? rentalApi.updateTenant(tenant.id, body) : rentalApi.createTenant(body);
    },
    onSuccess: (t) => {
      invalidate();
      toast.success(tenant ? "Tenant updated" : "Tenant added");
      onSaved?.(t);
      onClose();
    },
    onError: err.handle,
  });
  return (
    <FormDialog title={tenant ? "Edit tenant" : "Add tenant"} description="Reminders and receipts are emailed to the address here." onClose={onClose}>
      <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); err.clear(); save.mutate(); }}>
        <Field id="t-name" label="Business / tenant name" className="sm:col-span-2" error={err.fieldErrors.name}>
          <Input id="t-name" value={f.name} onChange={set("name")} required maxLength={160} autoFocus />
        </Field>
        <Field id="t-cp" label="Contact person"><Input id="t-cp" value={f.contactPerson} onChange={set("contactPerson")} maxLength={120} /></Field>
        <Field id="t-phone" label="Phone" error={err.fieldErrors.phone}><Input id="t-phone" inputMode="tel" value={f.phone} onChange={set("phone")} maxLength={20} /></Field>
        <Field id="t-email" label="Email" error={err.fieldErrors.email}><Input id="t-email" type="email" value={f.email} onChange={set("email")} maxLength={160} /></Field>
        <Field id="t-alt" label="Alternate phone" error={err.fieldErrors.alternatePhone}><Input id="t-alt" inputMode="tel" value={f.alternatePhone} onChange={set("alternatePhone")} maxLength={20} /></Field>
        <Field id="t-pan" label="PAN" error={err.fieldErrors.pan}><Input id="t-pan" value={f.pan} onChange={set("pan")} maxLength={10} className="uppercase" /></Field>
        <Field id="t-gst" label="GSTIN" error={err.fieldErrors.gstin}><Input id="t-gst" value={f.gstin} onChange={set("gstin")} maxLength={15} className="uppercase" /></Field>
        <Field id="t-addr" label="Address" className="sm:col-span-2"><Input id="t-addr" value={f.address} onChange={set("address")} maxLength={300} /></Field>
        <Field id="t-notes" label="Notes" className="sm:col-span-2"><Textarea id="t-notes" value={f.notes} onChange={set("notes")} maxLength={500} /></Field>
        {tenant && (
          <label className="flex items-center gap-2 text-sm">
            <input type="checkbox" className="size-4 accent-navy" checked={f.active} onChange={(e) => setF({ ...f, active: e.target.checked })} /> Active
          </label>
        )}
        <div className="sm:col-span-2"><FormError message={err.formError} /></div>
        <Actions pending={save.isPending} label={tenant ? "Save" : "Add tenant"} onClose={onClose} />
      </form>
    </FormDialog>
  );
}

export function DocumentFormDialog({ tenantId, doc, onClose }: { tenantId: number; doc?: TenantDocument; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const [f, setF] = useState({
    type: (doc?.type ?? "AGREEMENT") as DocumentType,
    title: doc?.title ?? "",
    documentNumber: doc?.documentNumber ?? "",
    link: doc?.link ?? "",
    expiryDate: doc?.expiryDate ?? "",
    verified: doc?.verified ?? false,
    notes: doc?.notes ?? "",
  });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const save = useMutation({
    mutationFn: () => {
      const body = { type: f.type, title: f.title.trim(), documentNumber: opt(f.documentNumber), link: opt(f.link), expiryDate: f.expiryDate || null, verified: f.verified, notes: opt(f.notes) };
      return doc ? rentalApi.updateDocument(tenantId, doc.id, body) : rentalApi.addDocument(tenantId, body);
    },
    onSuccess: () => {
      invalidate();
      toast.success(doc ? "Document updated" : "Document added");
      onClose();
    },
    onError: err.handle,
  });
  return (
    <FormDialog title={doc ? "Edit document" : "Add document"} description="Keep the file where you store it (Drive, scanner folder) and paste its link here." onClose={onClose}>
      <form className="grid gap-3 sm:grid-cols-2" onSubmit={(e) => { e.preventDefault(); err.clear(); save.mutate(); }}>
        <Field id="d-type" label="Type">
          <NativeSelect id="d-type" value={f.type} onChange={(e) => {
            const type = e.target.value as DocumentType;
            setF({ ...f, type, title: f.title || (DOCUMENT_TYPES.find((d) => d.value === type)?.label ?? "") });
          }}>
            {DOCUMENT_TYPES.map((d) => <option key={d.value} value={d.value}>{d.label}</option>)}
          </NativeSelect>
        </Field>
        <Field id="d-title" label="Title" error={err.fieldErrors.title}><Input id="d-title" value={f.title} onChange={set("title")} required maxLength={150} /></Field>
        <Field id="d-no" label="Document no."><Input id="d-no" value={f.documentNumber} onChange={set("documentNumber")} maxLength={60} /></Field>
        <Field id="d-exp" label="Expires on"><DateInput id="d-exp" value={f.expiryDate} onChange={set("expiryDate")} /></Field>
        <Field id="d-link" label="Link to file" className="sm:col-span-2" error={err.fieldErrors.link}><Input id="d-link" type="url" value={f.link} onChange={set("link")} placeholder="https://…" maxLength={500} /></Field>
        <Field id="d-notes" label="Notes" className="sm:col-span-2"><Input id="d-notes" value={f.notes} onChange={set("notes")} maxLength={500} /></Field>
        <label className="flex items-center gap-2 text-sm">
          <input type="checkbox" className="size-4 accent-navy" checked={f.verified} onChange={(e) => setF({ ...f, verified: e.target.checked })} /> Original verified
        </label>
        <div className="sm:col-span-2"><FormError message={err.formError} /></div>
        <Actions pending={save.isPending} label={doc ? "Save" : "Add document"} onClose={onClose} />
      </form>
    </FormDialog>
  );
}

// ─────────────────────────────────────────────── lease

function Section({ title, children }: { title: string; children: ReactNode }) {
  return (
    <fieldset className="grid gap-3 rounded-lg border border-line p-3 sm:col-span-full sm:grid-cols-3">
      <legend className="px-1 text-xs font-bold tracking-wider text-subtle uppercase">{title}</legend>
      {children}
    </fieldset>
  );
}

/**
 * New lease (optionally active straight away, with deposit received and old dues),
 * or edit. After activation, unit/tenant/start/rent are locked: rent changes go
 * through "Change rent".
 */
export function LeaseFormDialog({ lease, presetUnitId, onClose, onSaved }: { lease?: Lease; presetUnitId?: number; onClose: () => void; onSaved?: (l: Lease) => void }) {
  const invalidate = useInvalidateRentals();
  const err = useServerErrors();
  const locked = Boolean(lease && lease.status !== "DRAFT");
  const capabilities = useQuery({ queryKey: [...RK, "lease-capabilities"], queryFn: rentalApi.leaseCapabilities, retry: false });
  const units = useQuery({ queryKey: [...RK, "units", "pick"], queryFn: () => rentalApi.units() });
  const tenants = useQuery({ queryKey: [...RK, "tenants", "pick"], queryFn: () => rentalApi.tenants({ size: 100 }) });
  const history = useQuery({ queryKey: [...RK, "lease", lease?.id, "rent"], queryFn: () => rentalApi.rentChanges(lease!.id), enabled: !!lease });
  const [scheduleEdits, setScheduleEdits] = useState<{ id?: number; effectiveFrom: string; newRent: string; reason: string }[] | null>(null);
  const schedule = scheduleEdits ?? (history.data ?? []).map((s) => ({ id: s.id, effectiveFrom: s.effectiveFrom, newRent: String(s.newRent), reason: s.reason ?? "" }));
  const start = lease?.startDate ?? todayIso();
  const paymentKey = useRef(0);
  const [historicalPayments, setHistoricalPayments] = useState<{
    key: number; month: string; amount: string | null; receivedOn: string; mode: RentPaymentMode;
  }[]>([]);
  const [f, setF] = useState({
    unitId: String(lease?.unitId ?? presetUnitId ?? ""),
    tenantId: String(lease?.tenantId ?? ""),
    startDate: start,
    endDate: lease?.endDate ?? addDays(start, 334),
    termMonths: "11",
    monthlyRent: lease ? String(lease.monthlyRent) : "",
    securityDeposit: lease ? String(lease.securityDeposit) : "",
    rentDueTiming: lease?.rentDueTiming ?? "CYCLE_END" as RentDueTiming,
    noticePeriodDays: String(lease?.noticePeriodDays ?? 30),
    remindersEnabled: lease?.remindersEnabled ?? true,
    notes: lease?.notes ?? "",
    activate: true,
    depositReceived: null as string | null,
    depositReceivedOn: start,
    depositMode: "UPI" as RentPaymentMode,
    openingBalance: "",
  });
  const set = (k: keyof typeof f) => (e: { target: { value: string } }) => setF({ ...f, [k]: e.target.value });
  const unitList = (units.data ?? []).filter((u) => u.active && (String(u.id) === f.unitId || (!u.currentLease && u.status !== "MAINTENANCE" && u.status !== "OWNER_OCCUPIED")));
  const tenantList = (tenants.data?.content ?? []).filter((t) => t.active || String(t.id) === f.tenantId);
  const today = todayIso();
  const includeCurrent = canRecordCurrentCycle(f.startDate, f.endDate, today, f.rentDueTiming);
  const rentMonths = monthsBetween(f.startDate, includeCurrent ? today : addDays(startOfMonth(today), -1));
  const selectedMonths = new Set(historicalPayments.map((payment) => payment.month));
  const availableMonths = rentMonths.filter((month) => !selectedMonths.has(month));
  const paymentAmounts = historicalPaymentAmounts(historicalPayments, rentMonths, f.startDate, f.endDate, f.monthlyRent, schedule);
  const depositReceived = f.depositReceived ?? f.securityDeposit;

  const save = useMutation({
    mutationFn: () => {
      const body: LeaseInput = {
        unitId: Number(f.unitId),
        tenantId: Number(f.tenantId),
        startDate: f.startDate,
        endDate: f.endDate,
        monthlyRent: num(f.monthlyRent) ?? 0,
        securityDeposit: num(f.securityDeposit) ?? 0,
        rentDueDay: lease?.rentDueDay,
        rentDueTiming: f.rentDueTiming,
        graceDays: lease?.graceDays ?? 0,
        lateFeeType: lease?.lateFeeType,
        lateFeeValue: lease?.lateFeeValue,
        escalationPercent: lease?.escalationPercent,
        escalationAmount: lease?.escalationAmount,
        escalationIntervalMonths: lease?.escalationIntervalMonths,
        gstApplicable: lease?.gstApplicable,
        gstRatePercent: lease?.gstRatePercent,
        lockInMonths: lease?.lockInMonths ?? 0,
        noticePeriodDays: num(f.noticePeriodDays),
        remindersEnabled: f.remindersEnabled,
        notes: opt(f.notes),
        rentSchedule: schedule.map((s) => ({ id: s.id, effectiveFrom: s.effectiveFrom, newRent: num(s.newRent) ?? 0, reason: opt(s.reason) })),
      };
      if (lease) return rentalApi.updateLease(lease.id, body);
      return rentalApi.createLease({
        ...body,
        activate: f.activate,
        ...(f.activate ? { depositReceived: num(depositReceived), depositReceivedOn: f.depositReceivedOn, depositMode: f.depositMode, openingBalance: num(f.openingBalance),
          historicalPayments: historicalPayments.map((p, index) => ({ month: p.month, amount: num(paymentAmounts[index]) ?? 0, receivedOn: p.receivedOn, mode: p.mode })) } : {}),
      });
    },
    onSuccess: (l) => {
      invalidate();
      if (l.rentDueTiming !== f.rentDueTiming) {
        toast.error("Lease saved, but payment timing was not saved. Update and restart the Rental Service before trying again.");
      } else {
        toast.success(lease ? "Lease updated" : l.status === "ACTIVE" ? `Lease ${l.leaseNumber} is active` : `Draft ${l.leaseNumber} saved`);
      }
      onSaved?.(l);
      onClose();
    },
    onError: err.handle,
  });

  return (
    <FormDialog wide title={lease ? `Edit ${lease.leaseNumber}` : "New lease"} description={locked ? "Unit, tenant, start date and rent are fixed once a lease is active. Use 'Change rent' to revise the rent." : "The agreement for one unit and one tenant."} onClose={onClose}>
      <form className="grid gap-3 sm:grid-cols-3" onSubmit={(e) => { e.preventDefault(); if (!capabilities.data?.rentDueTiming) return; err.clear(); save.mutate(); }}>
        {!capabilities.data?.rentDueTiming && <div role="status" className="text-sm text-error sm:col-span-3">
          {capabilities.isPending ? "Checking Rental Service..." : <>Could not verify payment timing support. Update and restart the Rental Service, and check its connection. <Button type="button" variant="outline" onClick={() => capabilities.refetch()}>Retry</Button></>}
        </div>}
        <Section title="Who and where">
          <Field id="l-unit" label="Unit" className="sm:col-span-2" error={err.fieldErrors.unitId}>
            <NativeSelect id="l-unit" value={f.unitId} onChange={(e) => {
              const u = unitList.find((x) => String(x.id) === e.target.value);
              setF({ ...f, unitId: e.target.value, monthlyRent: f.monthlyRent || (u?.expectedRent ? String(u.expectedRent) : "") });
            }} disabled={locked} required>
              <option value="">{units.isLoading ? "Loading…" : "Choose a vacant unit…"}</option>
              {unitList.map((u) => <option key={u.id} value={u.id}>{u.unitNumber} — {u.propertyName}</option>)}
            </NativeSelect>
          </Field>
          <Field id="l-tenant" label="Tenant" error={err.fieldErrors.tenantId}>
            <NativeSelect id="l-tenant" value={f.tenantId} onChange={set("tenantId")} disabled={locked} required>
              <option value="">{tenants.isLoading ? "Loading…" : "Choose…"}</option>
              {tenantList.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
            </NativeSelect>
          </Field>
        </Section>

        <Section title="Term and rent">
          <p className="text-xs text-subtle sm:col-span-3">Each cycle starts on the lease&apos;s start day (or the last day of a shorter month). Full rent is payable even if the tenant moves out during a cycle.</p>
          <Field id="l-start" label="Start date" error={err.fieldErrors.startDate}>
            <DateInput id="l-start" value={f.startDate} onChange={(e) => setF({
              ...f,
              startDate: e.target.value,
              endDate: endAfterMonths(e.target.value, Number(f.termMonths)) || f.endDate,
            })} disabled={locked} required />
          </Field>
          <Field id="l-term" label="Agreement term" hint="End date is calculated automatically">
            <NativeSelect id="l-term" value={f.termMonths} onChange={(e) => {
              const termMonths = e.target.value;
              setF({ ...f, termMonths, endDate: termMonths === "CUSTOM" ? f.endDate : endAfterMonths(f.startDate, Number(termMonths)) });
            }} disabled={locked}>
              <option value="11">11 months</option><option value="22">22 months</option><option value="33">33 months</option><option value="CUSTOM">Custom</option>
            </NativeSelect>
          </Field>
          <Field id="l-end" label="End date" error={err.fieldErrors.endDate} hint="Leave-and-licence is usually 11 months.">
            <DateInput id="l-end" value={f.endDate} onChange={set("endDate")} disabled={locked || f.termMonths !== "CUSTOM"} required />
          </Field>
          <Field id="l-rent" label={locked ? "Monthly rent (₹)" : "Starting monthly rent (₹)"} hint={locked ? undefined : "Rent before the first scheduled change."} error={err.fieldErrors.monthlyRent}>
            <Input id="l-rent" inputMode="decimal" value={f.monthlyRent} onChange={set("monthlyRent")} disabled={locked} required />
          </Field>
          <Field id="l-dep" label="Security deposit (₹)" error={err.fieldErrors.securityDeposit}>
            <Input id="l-dep" inputMode="decimal" value={f.securityDeposit} onChange={set("securityDeposit")} />
          </Field>
          <Field id="l-timing" label="Rent payment timing" hint="Changes apply only to newly generated invoices.">
            <NativeSelect id="l-timing" value={f.rentDueTiming} onChange={(e) => setF({ ...f, rentDueTiming: e.target.value as RentDueTiming })}>
              <option value="CYCLE_START">Cycle start (advance)</option>
              <option value="CYCLE_END">Day after cycle ends</option>
            </NativeSelect>
          </Field>
          <p className="text-xs text-subtle sm:col-span-3">{f.rentDueTiming === "CYCLE_START" ? "Example: 10 Dec–9 Jan rent is due on 10 Dec." : "Example: 10 Dec–9 Jan rent is due on 10 Jan, or the day after move-out if earlier."}</p>
          <Field id="l-notice" label="Notice period (days)"><Input id="l-notice" type="number" min={0} value={f.noticePeriodDays} onChange={set("noticePeriodDays")} /></Field>
        </Section>

        <Section title="Rent schedule">
          <p className="text-xs text-subtle sm:col-span-3">Rent changes apply from the first cycle starting on or after the effective date. Existing past steps and invoices already raised cannot be changed.</p>
          {lease && history.isLoading && <p className="text-sm">Loading rent schedule…</p>}
          {lease && history.isError && <p role="alert" className="text-sm text-error">Could not load the rent schedule. Close and try again.</p>}
          {schedule.map((step, index) => {
            const readOnly = Boolean(lease && step.id && step.effectiveFrom <= todayIso());
            const change = (patch: Partial<typeof step>) => setScheduleEdits(schedule.map((s, i) => i === index ? { ...s, ...patch } : s));
            return (
              <div key={step.id ?? `new-${index}`} className="grid gap-2 sm:col-span-3 sm:grid-cols-[1fr_1fr_1fr_auto]">
                <Field id={`step-date-${index}`} label="Effective from"><DateInput id={`step-date-${index}`} value={step.effectiveFrom} onChange={(e) => change({ effectiveFrom: e.target.value })} disabled={readOnly} required /></Field>
                <Field id={`step-rent-${index}`} label="Rent (₹)"><Input id={`step-rent-${index}`} inputMode="decimal" value={step.newRent} onChange={(e) => change({ newRent: e.target.value })} disabled={readOnly} required /></Field>
                <Field id={`step-reason-${index}`} label="Reason"><Input id={`step-reason-${index}`} value={step.reason} onChange={(e) => change({ reason: e.target.value })} disabled={readOnly} maxLength={200} /></Field>
                {!readOnly && <Button type="button" variant="outline" className="self-end" onClick={() => setScheduleEdits(schedule.filter((_, i) => i !== index))}>Remove</Button>}
              </div>
            );
          })}
          <div className="sm:col-span-3"><Button type="button" variant="outline" disabled={!!lease && !history.isSuccess} onClick={() => setScheduleEdits([...schedule, { effectiveFrom: "", newRent: "", reason: "" }])}>Add rent step</Button></div>
        </Section>

        {!lease && (
          <Section title="Start now">
            <label className="flex items-center gap-2 text-sm sm:col-span-3">
              <input type="checkbox" className="size-4 accent-navy" checked={f.activate} onChange={(e) => setF({ ...f, activate: e.target.checked })} />
              Activate now — marks the unit occupied and raises the current rent cycle if it has started
            </label>
            {f.activate && (
              <>
                <Field id="l-depr" label="Deposit already received (₹)" error={err.fieldErrors.depositReceived} hint="Defaults to the security deposit. Change it if less or nothing was received.">
                  <Input id="l-depr" inputMode="decimal" value={depositReceived} onChange={set("depositReceived")} />
                </Field>
                <Field id="l-depd" label="Received on"><DateInput id="l-depd" value={f.depositReceivedOn} max={todayIso()} onChange={set("depositReceivedOn")} /></Field>
                <Field id="l-depm" label="Deposit mode">
                  <NativeSelect id="l-depm" value={f.depositMode} onChange={(e) => setF({ ...f, depositMode: e.target.value as RentPaymentMode })}>
                    {PAYMENT_MODES.filter((m) => m.value !== "TDS").map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
                  </NativeSelect>
                </Field>
                <Field id="l-open" label="Old dues to carry over (₹)" className="sm:col-span-3" error={err.fieldErrors.openingBalance}
                  hint="Only add dues not included in the monthly rent invoices below, to avoid charging twice.">
                  <Input id="l-open" inputMode="decimal" value={f.openingBalance} onChange={set("openingBalance")} />
                </Field>
                <div className="space-y-3 sm:col-span-3">
                  <div>
                    <p className="text-sm font-semibold">{f.rentDueTiming === "CYCLE_START" ? "Past and current rent payments" : "Past rent payments"}</p>
                    <p className="text-xs text-subtle">Add one payment per cycle. {f.rentDueTiming === "CYCLE_START" ? "The current cycle is available once it has started." : "Choose cycles starting through the previous month."} Rent is named for the month containing most cycle days. The suggested full rent can be edited; unpaid or partially paid cycles remain due.</p>
                  </div>
                  {historicalPayments.map((payment, index) => {
                    const change = (patch: Partial<typeof payment>) => setHistoricalPayments((items) => items.map((item) => item.key === payment.key ? { ...item, ...patch } : item));
                    const monthOptions = rentMonths.filter((month) => month === payment.month || !selectedMonths.has(month));
                    return (
                      <div key={payment.key} className="grid gap-2 rounded-lg border border-line p-3 sm:grid-cols-2">
                        <Field id={`hp-month-${payment.key}`} label="Rent month" error={err.fieldErrors[`historicalPayments[${index}].month`]}
                              hint={!rentMonths.length ? "No eligible rent cycles have started yet." : !monthOptions.length ? "All available months are selected." : undefined}>
                          <NativeSelect id={`hp-month-${payment.key}`} value={rentMonths.includes(payment.month) ? payment.month : ""} onChange={(e) => change({ month: e.target.value })} required>
                            <option value="">Select month…</option>
                            {monthOptions.map((month) => {
                              const cycle = rentCycleBounds(month, f.startDate, f.endDate);
                              return <option key={month} value={month}>{monthLabel(rentCycleMonth(cycle.start, cycle.end))} ({day(cycle.start)} – {day(cycle.end)})</option>;
                            })}
                          </NativeSelect>
                        </Field>
                        <Field id={`hp-amount-${payment.key}`} label="Amount paid (₹)" error={err.fieldErrors[`historicalPayments[${index}].amount`]}
                          hint={payment.month && payment.amount === null && !paymentAmounts[index] ? "Check rent and schedule; or enter the amount manually." : undefined}>
                          <Input id={`hp-amount-${payment.key}`} type="number" min="0.01" step="0.01" value={paymentAmounts[index]} onChange={(e) => change({ amount: e.target.value })} required />
                        </Field>
                        <Field id={`hp-date-${payment.key}`} label="Paid on" error={err.fieldErrors[`historicalPayments[${index}].receivedOn`]}>
                          <DateInput id={`hp-date-${payment.key}`} value={payment.receivedOn} max={todayIso()} onChange={(e) => change({ receivedOn: e.target.value })} required />
                        </Field>
                        <Field id={`hp-mode-${payment.key}`} label="Mode">
                          <NativeSelect id={`hp-mode-${payment.key}`} value={payment.mode} onChange={(e) => change({ mode: e.target.value as RentPaymentMode })}>
                            {PAYMENT_MODES.map((m) => <option key={m.value} value={m.value}>{m.label}</option>)}
                          </NativeSelect>
                        </Field>
                        <div className="sm:col-span-2"><Button type="button" variant="outline" onClick={() => setHistoricalPayments((items) => items.filter((item) => item.key !== payment.key))}>Remove payment</Button></div>
                      </div>
                    );
                  })}
                  <Button type="button" variant="outline" disabled={!availableMonths.length} onClick={() => {
                    paymentKey.current += 1;
                    setHistoricalPayments((items) => [...items, { key: paymentKey.current, month: "", amount: null, receivedOn: todayIso(), mode: "UPI" }]);
                  }}>Add rent payment</Button>
                  {rentMonths.length > 0 && !availableMonths.length && <p className="text-xs text-subtle">All available months are selected.</p>}
                </div>
              </>
            )}
          </Section>
        )}

        <Field id="l-notes" label="Notes" className="sm:col-span-3"><Textarea id="l-notes" value={f.notes} onChange={set("notes")} maxLength={1000} /></Field>
        <label className="flex items-center gap-2 text-sm sm:col-span-3">
          <input type="checkbox" className="size-4 accent-navy" checked={f.remindersEnabled} onChange={(e) => setF({ ...f, remindersEnabled: e.target.checked })} /> Email the tenant invoices, receipts and reminders
        </label>
        <div className="sm:col-span-3"><FormError message={err.formError} /></div>
        <Actions pending={save.isPending || (!!lease && !history.isSuccess)} disabled={!capabilities.data?.rentDueTiming} label={lease ? "Save" : f.activate ? "Create & activate" : "Save draft"} onClose={onClose} />
      </form>
    </FormDialog>
  );
}
