"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { day, InvoiceStatusBadge, LeaseStatusBadge, RK, UnitStatusBadge } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { allRentalPages as allPages, rentalApi } from "@/lib/api/rental";
import { endOfMonth, startOfMonth } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import { MODE_LABEL } from "@/lib/utils/rental";
import type { RentalDashboard } from "@/types/rental";

export type DashboardBreakdown = "occupancy" | "rentRoll" | "collected" | "outstanding" | "deposits" | "advances" | "notice" | "maintenance";

function sumMoney(values: number[]) {
  return values.reduce((total, value) => total + Math.round(value * 100), 0) / 100;
}

function Calculation({ label, values }: { label: string; values: number[] }) {
  return (
    <div className="mb-4 rounded-xl border border-line bg-surface p-4 text-sm">
      <p className="font-bold text-navy">{label}</p>
      <p className="mt-1 break-words tabular-nums">
        {values.length === 0 ? formatPrice(0) : values.map((value, index) => (
          <span key={index}>{index === 0 ? (value < 0 ? "− " : "") : (value < 0 ? " − " : " + ")}{formatPrice(Math.abs(value))}</span>
        ))}
        {" = "}<strong>{formatPrice(sumMoney(values))}</strong>
      </p>
    </div>
  );
}

function ChangedNotice({ actual, shown }: { actual: number; shown: number }) {
  return Math.round(actual * 100) === Math.round(shown * 100) ? null : (
    <p role="status" className="mb-3 text-sm text-amber-700">Data changed since the dashboard loaded. Close this view and refresh the dashboard for the latest total.</p>
  );
}

function LoadError({ retry }: { retry: () => void }) {
  return <ErrorState description="Could not load the breakdown." action={<Button onClick={retry}>Try again</Button>} />;
}

function UnitBreakdown({ kind, dashboard }: { kind: "occupancy" | "notice" | "maintenance"; dashboard: RentalDashboard }) {
  const q = useQuery({ queryKey: [...RK, "dashboard-breakdown", "units"], queryFn: () => rentalApi.units() });
  if (q.isPending) return <p role="status">Loading units…</p>;
  if (q.isError) return <LoadError retry={() => q.refetch()} />;
  const units = q.data.filter((unit) => unit.active && unit.status !== "OWNER_OCCUPIED");
  const occupied = units.filter((unit) => unit.status === "OCCUPIED").length;
  const notice = units.filter((unit) => unit.status === "NOTICE_PERIOD").length;
  const maintenance = units.filter((unit) => unit.status === "MAINTENANCE").length;
  const letCount = occupied + notice;
  const percentage = units.length ? Math.round((letCount * 1000) / units.length) / 10 : 0;
  const rows = kind === "notice" ? units.filter((u) => u.status === "NOTICE_PERIOD")
    : kind === "maintenance" ? units.filter((u) => u.status === "MAINTENANCE") : units;
  const actual = kind === "occupancy" ? percentage : kind === "notice" ? notice : maintenance;
  const shown = kind === "occupancy" ? dashboard.occupancyPercent : kind === "notice" ? dashboard.noticeUnits : dashboard.maintenanceUnits;
  return (
    <>
      <ChangedNotice actual={actual} shown={shown} />
      <div className="mb-4 rounded-xl border border-line bg-surface p-4 text-sm">
        {kind === "occupancy" ? (
          units.length ? <p>Occupied {occupied} + under notice {notice} = <strong>{letCount} let</strong>; {letCount} ÷ {units.length} active units × 100 = <strong>{percentage}%</strong>.</p>
            : <p>No active units; occupancy is <strong>0%</strong>.</p>
        ) : <p><strong>{rows.length}</strong> active unit(s) {kind === "notice" ? "under notice" : "under maintenance"}.</p>}
      </div>
      <AdminTable head={["Unit", "Property", "Status", "Tenant"]} minWidth="35rem">
        {rows.length === 0 ? <TableMessage colSpan={4}>No matching units.</TableMessage> : rows.map((unit) => (
          <tr key={unit.id}>
            <Td className="font-semibold">{unit.unitNumber}</Td>
            <Td>{unit.propertyName}</Td>
            <Td><UnitStatusBadge status={unit.status} /></Td>
            <Td>{unit.currentLease ? <Link className="text-navy hover:underline" href={`/admin/rentals/leases/${unit.currentLease.id}`}>{unit.currentLease.tenantName}</Link> : "—"}</Td>
          </tr>
        ))}
      </AdminTable>
    </>
  );
}

function RentRollBreakdown({ dashboard }: { dashboard: RentalDashboard }) {
  const q = useQuery({
    queryKey: [...RK, "dashboard-breakdown", "rent-roll"],
    queryFn: async () => {
      const [active, notice] = await Promise.all([
        allPages((page) => rentalApi.leases({ status: "ACTIVE", page, size: 100 })),
        allPages((page) => rentalApi.leases({ status: "NOTICE", page, size: 100 })),
      ]);
      return [...active, ...notice];
    },
  });
  if (q.isPending) return <p role="status">Loading leases…</p>;
  if (q.isError) return <LoadError retry={() => q.refetch()} />;
  const values = q.data.map((lease) => lease.monthlyRent);
  return (
    <>
      <ChangedNotice actual={sumMoney(values)} shown={dashboard.monthlyRentRoll} />
      <p className="mb-3 text-sm text-subtle">Current monthly rent for active leases, including leases under notice; this is not the amount collected.</p>
      <Calculation label="Monthly rent roll" values={values} />
      <AdminTable head={["Tenant", "Unit", "Lease", "Monthly rent"]} minWidth="38rem">
        {q.data.length === 0 ? <TableMessage colSpan={4}>No running leases.</TableMessage> : q.data.map((lease) => (
          <tr key={lease.id}>
            <Td><Link className="font-medium text-navy hover:underline" href={`/admin/rentals/leases/${lease.id}`}>{lease.tenantName}</Link></Td>
            <Td>{lease.unitNumber}</Td>
            <Td><LeaseStatusBadge status={lease.status} /></Td>
            <Td className="font-semibold tabular-nums">{formatPrice(lease.monthlyRent)}</Td>
          </tr>
        ))}
      </AdminTable>
    </>
  );
}

function CollectionBreakdown({ dashboard }: { dashboard: RentalDashboard }) {
  const from = startOfMonth(dashboard.asOf);
  const to = endOfMonth(dashboard.asOf);
  const q = useQuery({
    queryKey: [...RK, "dashboard-breakdown", "collected", from, to],
    queryFn: async () => {
      const [payments, income] = await Promise.all([
        allPages((page) => rentalApi.payments({ from, to, page, size: 100 })),
        rentalApi.unitIncome(from, to),
      ]);
      return { payments: payments.filter((payment) => !payment.voided && payment.mode !== "DEPOSIT_ADJUSTMENT"), income };
    },
  });
  if (q.isPending) return <p role="status">Loading payments…</p>;
  if (q.isError) return <LoadError retry={() => q.refetch()} />;
  const values = q.data.payments.map((payment) => payment.amount);
  const billedRows = q.data.income.rows.filter((row) => row.billed !== 0);
  return (
    <>
      <ChangedNotice actual={sumMoney(values)} shown={dashboard.collectedThisMonth} />
      <ChangedNotice actual={q.data.income.billed} shown={dashboard.billedThisMonth} />
      <p className="mb-3 text-sm text-subtle">Calendar month {day(from)}–{day(to)}. Voided payments and deposit adjustments are excluded; TDS is included.</p>
      <Calculation label="Payments collected" values={values} />
      <AdminTable head={["Tenant", "Unit", "Received", "Mode", "Amount"]} minWidth="40rem">
        {q.data.payments.length === 0 ? <TableMessage colSpan={5}>No payments in this month.</TableMessage> : q.data.payments.map((payment) => (
          <tr key={payment.id}>
            <Td><Link className="font-medium text-navy hover:underline" href={`/admin/rentals/leases/${payment.leaseId}`}>{payment.tenantName}</Link></Td>
            <Td>{payment.unitNumber}</Td><Td>{day(payment.receivedOn)}</Td><Td>{MODE_LABEL[payment.mode]}</Td>
            <Td className="font-semibold tabular-nums">{formatPrice(payment.amount)}</Td>
          </tr>
        ))}
      </AdminTable>
      <div className="mt-4"><Calculation label="Billed this month by unit" values={billedRows.map((row) => row.billed)} /></div>
      <p className="mb-3 text-sm text-subtle">Billed uses invoice issue date, including historical invoices issued this month; it is not limited to this month&apos;s rent.</p>
      <AdminTable head={["Unit", "Property", "Billed"]} minWidth="30rem">
        {billedRows.length === 0 ? <TableMessage colSpan={3}>No invoices issued in this month.</TableMessage> : billedRows.map((row) => (
          <tr key={row.unitId}><Td>{row.unitNumber}</Td><Td>{row.propertyName}</Td><Td className="font-semibold tabular-nums">{formatPrice(row.billed)}</Td></tr>
        ))}
      </AdminTable>
    </>
  );
}

function OutstandingBreakdown({ dashboard }: { dashboard: RentalDashboard }) {
  const q = useQuery({
    queryKey: [...RK, "dashboard-breakdown", "open-invoices"],
    queryFn: () => allPages((page) => rentalApi.invoices({ openOnly: true, page, size: 100 })),
  });
  if (q.isPending) return <p role="status">Loading invoices…</p>;
  if (q.isError) return <LoadError retry={() => q.refetch()} />;
  const overdue = q.data.filter((invoice) => invoice.status === "OVERDUE");
  return (
    <>
      <ChangedNotice actual={sumMoney(q.data.map((invoice) => invoice.balance))} shown={dashboard.outstanding} />
      <ChangedNotice actual={sumMoney(overdue.map((invoice) => invoice.balance))} shown={dashboard.overdue} />
      <p className="mb-3 text-sm text-subtle">Outstanding includes unpaid invoices not yet due. Overdue uses the invoice&apos;s recorded overdue status.</p>
      <Calculation label="Outstanding invoice balances" values={q.data.map((invoice) => invoice.balance)} />
      <Calculation label="Overdue invoice balances" values={overdue.map((invoice) => invoice.balance)} />
      <AdminTable head={["Tenant", "Unit", "Invoice", "Due", "Status", "Balance"]} minWidth="48rem">
        {q.data.length === 0 ? <TableMessage colSpan={6}>No outstanding invoices.</TableMessage> : q.data.map((invoice) => (
          <tr key={invoice.id}>
            <Td><Link className="font-medium text-navy hover:underline" href={`/admin/rentals/leases/${invoice.leaseId}`}>{invoice.tenantName}</Link></Td>
            <Td>{invoice.unitNumber}</Td><Td>{invoice.invoiceNumber}</Td><Td>{day(invoice.dueDate)}</Td>
            <Td><InvoiceStatusBadge status={invoice.status} /></Td><Td className="font-semibold tabular-nums">{formatPrice(invoice.balance)}</Td>
          </tr>
        ))}
      </AdminTable>
      <Link href="/admin/rentals/reports" className="mt-3 inline-block text-sm text-navy hover:underline">View outstanding report</Link>
    </>
  );
}

function AdvanceBreakdown({ dashboard }: { dashboard: RentalDashboard }) {
  const q = useQuery({
    queryKey: [...RK, "dashboard-breakdown", "advances"],
    queryFn: async () => (await allPages((page) => rentalApi.payments({ page, size: 100 }))).filter((payment) => !payment.voided && payment.advance > 0),
  });
  if (q.isPending) return <p role="status">Loading advances…</p>;
  if (q.isError) return <LoadError retry={() => q.refetch()} />;
  const values = q.data.map((payment) => payment.advance);
  return (
    <>
      <ChangedNotice actual={sumMoney(values)} shown={dashboard.advances} />
      <p className="mb-3 text-sm text-subtle">Advance is the unallocated part of non-voided payments: amount received minus amount allocated to invoices.</p>
      <Calculation label="Advance held" values={values} />
      <AdminTable head={["Tenant", "Unit", "Receipt", "Received", "Allocated", "Advance"]} minWidth="45rem">
        {q.data.length === 0 ? <TableMessage colSpan={6}>No unallocated advances.</TableMessage> : q.data.map((payment) => (
          <tr key={payment.id}>
            <Td><Link className="font-medium text-navy hover:underline" href={`/admin/rentals/leases/${payment.leaseId}`}>{payment.tenantName}</Link></Td>
            <Td>{payment.unitNumber}</Td><Td>{payment.receiptNumber}</Td>
            <Td>{formatPrice(payment.amount)}</Td><Td>{formatPrice(payment.allocatedAmount)}</Td><Td className="font-semibold">{formatPrice(payment.advance)}</Td>
          </tr>
        ))}
      </AdminTable>
    </>
  );
}

export function DashboardBreakdownDetails({ kind, dashboard }: { kind: Exclude<DashboardBreakdown, "deposits">; dashboard: RentalDashboard }) {
  if (kind === "occupancy" || kind === "notice" || kind === "maintenance") return <UnitBreakdown kind={kind} dashboard={dashboard} />;
  if (kind === "rentRoll") return <RentRollBreakdown dashboard={dashboard} />;
  if (kind === "collected") return <CollectionBreakdown dashboard={dashboard} />;
  if (kind === "outstanding") return <OutstandingBreakdown dashboard={dashboard} />;
  return <AdvanceBreakdown dashboard={dashboard} />;
}
