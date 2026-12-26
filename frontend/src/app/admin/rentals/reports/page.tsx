"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { DepositReportDetails } from "@/components/admin/rental/deposit-report";
import { DateInput, day, LeaseStatusBadge, Pills, RK, Stat, UnitStatusBadge, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { rentalApi } from "@/lib/api/rental";
import { RANGE_PRESETS, presetRange, type RangePreset } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import { MODE_LABEL, monthLabel } from "@/lib/utils/rental";
import type { RentPaymentMode } from "@/types/rental";

type Report = "outstanding" | "collections" | "units" | "deposits";

const amt = (v: number) => (v > 0 ? formatPrice(v) : <span className="text-subtle">—</span>);

function RangePicker({ from, to, onChange }: { from: string; to: string; onChange: (r: { from: string; to: string }) => void }) {
  const [preset, setPreset] = useState<RangePreset | "custom">("thisMonth");
  return (
    <div className="mb-4 flex flex-wrap items-end gap-3">
      <Pills label="Period" value={preset} onChange={(p) => { setPreset(p); if (p !== "custom") onChange(presetRange(p)); }}
        options={[...RANGE_PRESETS.filter((p) => ["thisMonth", "lastMonth", "thisYear"].includes(p.value)), { value: "custom", label: "Custom" }]} />
      {preset === "custom" && (
        <>
          <Field id="r-from" label="From" className="w-40"><DateInput id="r-from" value={from} onChange={(e) => onChange({ from: e.target.value, to })} className="h-9 bg-white" /></Field>
          <Field id="r-to" label="To" className="w-40"><DateInput id="r-to" value={to} onChange={(e) => onChange({ from, to: e.target.value })} className="h-9 bg-white" /></Field>
        </>
      )}
    </div>
  );
}

function Outstanding() {
  const q = useQuery({ queryKey: [...RK, "report", "outstanding"], queryFn: rentalApi.outstanding });
  const r = q.data;
  const order = useRowOrder("rental-report-outstanding-order", (r?.rows ?? []).map((row) => ({ ...row, id: row.leaseId })));
  return (
    <>
      <section className="mb-4 grid grid-cols-2 gap-3 md:grid-cols-6">
        <Stat label="Total due" value={r ? formatPrice(r.total) : "…"} tone="amber" />
        <Stat label="Not yet due" value={r ? formatPrice(r.notYetDue) : "…"} />
        <Stat label="1–30 days late" value={r ? formatPrice(r.days0to30) : "…"} />
        <Stat label="31–60 days" value={r ? formatPrice(r.days31to60) : "…"} tone="amber" />
        <Stat label="61–90 days" value={r ? formatPrice(r.days61to90) : "…"} tone="red" />
        <Stat label="Over 90 days" value={r ? formatPrice(r.over90) : "…"} tone="red" />
      </section>
      <p className="mb-2 text-xs text-subtle">Drag ⋮⋮ to reorder rows. Order is saved in this browser.</p>
      <AdminTable head={["Tenant", "Unit", "Lease", "Total due", "Not due", "1–30", "31–60", "61–90", "90+", "Last paid"]} minWidth="68rem">
        {q.isLoading ? <TableMessage colSpan={10}>Loading…</TableMessage> : q.isError ? <TableMessage colSpan={10}>Could not load pending rent. Please try again.</TableMessage> : !order.sorted.length ? <TableMessage colSpan={10}>Nothing outstanding.</TableMessage> : order.sorted.map((x) => (
          <tr key={x.leaseId} draggable onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; order.setDragging(x.leaseId); }}
            onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); order.drop(x.leaseId); }} onDragEnd={() => order.setDragging(null)}>
            <Td><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span><Link href={`/admin/rentals/leases/${x.leaseId}`} className="font-medium text-navy hover:underline">{x.tenantName}</Link>{x.tenantPhone && <span className="block text-xs text-subtle">{x.tenantPhone}</span>}</Td>
            <Td>{x.unitNumber}<span className="block text-xs text-subtle">{x.propertyName}</span></Td>
            <Td><LeaseStatusBadge status={x.leaseStatus} /></Td>
            <Td className="font-semibold text-amber-700 tabular-nums">{formatPrice(x.outstanding)}</Td>
            <Td className="tabular-nums">{amt(x.notYetDue)}</Td>
            <Td className="tabular-nums">{amt(x.days0to30)}</Td>
            <Td className="tabular-nums">{amt(x.days31to60)}</Td>
            <Td className="tabular-nums text-error">{amt(x.days61to90)}</Td>
            <Td className="tabular-nums text-error">{amt(x.over90)}</Td>
            <Td className="whitespace-nowrap">{day(x.lastPaymentOn)}</Td>
          </tr>
        ))}
      </AdminTable>
    </>
  );
}

function Collections() {
  const [range, setRange] = useState(presetRange("thisMonth"));
  const q = useQuery({ queryKey: [...RK, "report", "collections", range], queryFn: () => rentalApi.collections(range.from, range.to) });
  const r = q.data;
  return (
    <>
      <RangePicker {...range} onChange={setRange} />
      <section className="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Collected" value={r ? formatPrice(r.total) : "…"} tone="green" sub={r ? `${r.payments} payment(s)` : undefined} />
        {r && Object.entries(r.byMode).map(([mode, v]) => (
          <Stat key={mode} label={MODE_LABEL[mode as RentPaymentMode]} value={formatPrice(v)} sub={mode === "DEPOSIT_ADJUSTMENT" ? "Not in the total" : mode === "TDS" ? "Claim via Form 26AS" : undefined} />
        ))}
      </section>
      <div className="grid gap-5 lg:grid-cols-2">
        <AdminTable head={["Month", "Payments", "Collected"]} minWidth="20rem">
          {!r?.byMonth.length ? <TableMessage colSpan={3}>{q.isLoading ? "Loading…" : "No payments in this period."}</TableMessage> : r.byMonth.map((m) => (
            <tr key={m.period}><Td>{monthLabel(m.period)}</Td><Td>{m.payments}</Td><Td className="font-semibold tabular-nums">{formatPrice(m.amount)}</Td></tr>
          ))}
        </AdminTable>
        <AdminTable head={["Property", "Payments", "Collected"]} minWidth="20rem">
          {!r?.byProperty.length ? <TableMessage colSpan={3}>{q.isLoading ? "Loading…" : "No payments in this period."}</TableMessage> : r.byProperty.map((m) => (
            <tr key={m.period}><Td>{m.period}</Td><Td>{m.payments}</Td><Td className="font-semibold tabular-nums">{formatPrice(m.amount)}</Td></tr>
          ))}
        </AdminTable>
      </div>
    </>
  );
}

function UnitIncome() {
  const [range, setRange] = useState(presetRange("thisMonth"));
  const q = useQuery({ queryKey: [...RK, "report", "units", range], queryFn: () => rentalApi.unitIncome(range.from, range.to) });
  const r = q.data;
  return (
    <>
      <RangePicker {...range} onChange={setRange} />
      <section className="mb-4 grid grid-cols-3 gap-3">
        <Stat label="Billed" value={r ? formatPrice(r.billed) : "…"} />
        <Stat label="Collected" value={r ? formatPrice(r.collected) : "…"} tone="green" />
        <Stat label="Due now" value={r ? formatPrice(r.outstanding) : "…"} tone="amber" />
      </section>
      <AdminTable head={["Unit", "Property", "Status", "Tenant", "Billed", "Collected", "Due now"]} minWidth="52rem">
        {!r?.rows.length ? <TableMessage colSpan={7}>{q.isLoading ? "Loading…" : "No units yet."}</TableMessage> : r.rows.map((u) => (
          <tr key={u.unitId}>
            <Td className="font-semibold">{u.unitNumber}</Td>
            <Td>{u.propertyName}</Td>
            <Td><UnitStatusBadge status={u.status} /></Td>
            <Td>{u.currentTenant ?? <span className="text-subtle">—</span>}</Td>
            <Td className="tabular-nums">{amt(u.billed)}</Td>
            <Td className="tabular-nums">{amt(u.collected)}</Td>
            <Td className="tabular-nums">{u.outstanding > 0 ? <span className="font-semibold text-amber-700">{formatPrice(u.outstanding)}</span> : <span className="text-subtle">—</span>}</Td>
          </tr>
        ))}
      </AdminTable>
    </>
  );
}

function Reports() {
  const [report, setReport] = useState<Report>("outstanding");
  return (
    <>
      <AdminPageHeader
        title="Rental reports"
        description="Pending rent by age, collections, income per unit and security deposits."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/reports", label: "Reports" }]}
      />
      <div className="mb-4">
        <Pills label="Report" value={report} onChange={setReport} options={[
          { value: "outstanding", label: "Pending rent" }, { value: "collections", label: "Collections" },
          { value: "units", label: "Unit-wise income" }, { value: "deposits", label: "Deposits" },
        ]} />
      </div>
      {report === "outstanding" && <Outstanding />}
      {report === "collections" && <Collections />}
      {report === "units" && <UnitIncome />}
      {report === "deposits" && <DepositReportDetails />}
    </>
  );
}

export default function RentalReportsPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Reports />
    </RequireRole>
  );
}
