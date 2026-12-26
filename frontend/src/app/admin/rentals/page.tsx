"use client";

import { useMutation, useQuery } from "@tanstack/react-query";
import { BellRing, IndianRupee, Plus, RefreshCw } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { DashboardBreakdownDetails, type DashboardBreakdown } from "@/components/admin/rental/dashboard-breakdown";
import { DepositReportDetails } from "@/components/admin/rental/deposit-report";
import { LeaseFormDialog } from "@/components/admin/rental/forms";
import { day, InvoiceDialog, PaymentDialog, RK, useInvalidateRentals, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Skeleton } from "@/components/ui/skeleton";
import { rentalApi } from "@/lib/api/rental";
import { formatPrice } from "@/lib/utils/format";
import type { LeaseAlert } from "@/types/rental";

const breakdownTitles: Record<DashboardBreakdown, string> = {
  occupancy: "Occupancy",
  rentRoll: "Monthly rent roll",
  collected: "Collected this month",
  outstanding: "Outstanding",
  deposits: "Deposits held",
  advances: "Advance with you",
  notice: "Under notice",
  maintenance: "Under maintenance",
};

function DashboardCard({ label, value, sub, tone = "navy", onClick }: { label: string; value: string | number; sub?: string; tone?: "navy" | "green" | "amber"; onClick: () => void }) {
  const color = { navy: "text-navy", green: "text-green-700", amber: "text-amber-700" }[tone];
  return (
    <button type="button" onClick={onClick} className="rounded-xl border border-line bg-white p-4 text-left hover:border-navy focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-navy">
      <span className="block text-xs text-subtle">{label}</span>
      <span className={`mt-1 block font-heading text-2xl font-extrabold tabular-nums ${color}`}>{value}</span>
      <span className="mt-0.5 block text-xs text-subtle">{sub ? `${sub} · ` : ""}View breakdown</span>
    </button>
  );
}

function AlertList({ title, empty, rows, verb }: { title: string; empty: string; rows: LeaseAlert[]; verb: (days: number) => string }) {
  return (
    <section className="rounded-xl border border-line bg-white">
      <h2 className="border-b border-line px-4 py-3 text-sm font-bold text-navy">{title}</h2>
      {rows.length === 0 ? (
        <p className="px-4 py-6 text-sm text-subtle">{empty}</p>
      ) : (
        <ul className="divide-y divide-line">
          {rows.map((a) => (
            <li key={a.leaseId}>
              <Link href={`/admin/rentals/leases/${a.leaseId}`} className="flex items-center justify-between gap-3 px-4 py-2.5 text-sm hover:bg-surface">
                <span>
                  <span className="font-semibold">{a.tenantName}</span>
                  <span className="text-subtle"> · {a.unitNumber}, {a.propertyName}</span>
                </span>
                <span className="text-right text-xs whitespace-nowrap text-subtle">{day(a.endDate)} · {verb(a.days)}</span>
              </Link>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}

function Dashboard() {
  const invalidate = useInvalidateRentals();
  const [paying, setPaying] = useState(false);
  const [newLease, setNewLease] = useState(false);
  const [breakdown, setBreakdown] = useState<DashboardBreakdown | null>(null);
  const [invoiceId, setInvoiceId] = useState<number | null>(null);
  const dash = useQuery({ queryKey: [...RK, "dashboard"], queryFn: rentalApi.dashboard });
  const billing = useMutation({
    mutationFn: rentalApi.runBilling,
    onSuccess: () => { invalidate(); toast.success("Billing run complete: rent changes applied, current-cycle invoices checked, overdue updated"); },
    onError: () => toast.error("Billing run failed"),
  });
  const reminders = useMutation({
    mutationFn: rentalApi.runReminders,
    onSuccess: (r) => toast.success(`Reminders sent — due soon: ${r.dueSoon}, overdue: ${r.overdue}, expiring: ${r.leaseExpiring}`),
    onError: () => toast.error("Could not send reminders"),
  });
  const d = dash.data;
  const topDuesOrder = useRowOrder("rental-dashboard-top-dues-order", (d?.topDues ?? []).map((row) => ({ ...row, id: row.leaseId })));
  const upcomingOrder = useRowOrder("rental-dashboard-upcoming-dues-order", (d?.dueThisWeek ?? []).map((row) => ({ ...row, id: row.invoiceId })));

  return (
    <>
      <AdminPageHeader
        title="Rentals"
        description="Gala and shop rentals: occupancy, rent due and collected, deposits and agreements ending soon."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }]}
        actions={
          <>
            <Button variant="outline" onClick={() => billing.mutate()} disabled={billing.isPending} title="Runs automatically every night">
              <RefreshCw className={billing.isPending ? "animate-spin" : undefined} aria-hidden /> Run billing now
            </Button>
            <Button variant="outline" onClick={() => reminders.mutate()} disabled={reminders.isPending} title="Runs automatically every morning">
              <BellRing aria-hidden /> Send reminders
            </Button>
            <Button variant="outline" onClick={() => setNewLease(true)}><Plus aria-hidden /> New lease</Button>
            <Button onClick={() => setPaying(true)}><IndianRupee aria-hidden /> Record rent</Button>
          </>
        }
      />

      {dash.isError ? (
        <ErrorState description="Rental Service didn't respond. Check that it is running and registered with Eureka." action={<Button onClick={() => dash.refetch()}>Try again</Button>} />
      ) : !d ? (
        <div className="grid gap-3 md:grid-cols-4">{Array.from({ length: 8 }, (_, i) => <Skeleton key={i} className="h-24 rounded-xl" />)}</div>
      ) : (
        <div className="space-y-5">
          <section className="grid grid-cols-2 gap-3 md:grid-cols-4">
            <DashboardCard label="Occupancy" value={`${d.occupancyPercent}%`} sub={`${d.occupiedUnits + d.noticeUnits} of ${d.totalUnits} units let · ${d.vacantUnits} vacant`} onClick={() => setBreakdown("occupancy")} />
            <DashboardCard label="Monthly rent roll" value={formatPrice(d.monthlyRentRoll)} sub="Rent from all running leases" onClick={() => setBreakdown("rentRoll")} />
            <DashboardCard label="Collected this month" value={formatPrice(d.collectedThisMonth)} tone="green" sub={`Billed ${formatPrice(d.billedThisMonth)}`} onClick={() => setBreakdown("collected")} />
            <DashboardCard label="Outstanding" value={formatPrice(d.outstanding)} tone="amber" sub={`Overdue ${formatPrice(d.overdue)} · ${d.overdueInvoices} invoice(s)`} onClick={() => setBreakdown("outstanding")} />
            <DashboardCard label="Deposits held" value={formatPrice(d.depositsHeld)} onClick={() => setBreakdown("deposits")} />
            <DashboardCard label="Advance with you" value={formatPrice(d.advances)} sub="Paid ahead, used by the next invoices" onClick={() => setBreakdown("advances")} />
            <DashboardCard label="Under notice" value={d.noticeUnits} sub="Tenants moving out" onClick={() => setBreakdown("notice")} />
            <DashboardCard label="Under maintenance" value={d.maintenanceUnits} onClick={() => setBreakdown("maintenance")} />
          </section>

          {d.endedNeedsAction.length > 0 && (
            <AlertList title="Agreement ended — renew or close" empty="" rows={d.endedNeedsAction} verb={(n) => `ended ${n} day(s) ago`} />
          )}

          <div className="grid gap-5 lg:grid-cols-2">
            <section>
              <h2 className="mb-2 text-sm font-bold text-navy">Biggest dues</h2>
              <p className="mb-2 text-xs text-subtle">Drag rows to reorder. Oldest due is the earliest unpaid invoice date, which may be upcoming.</p>
              <AdminTable head={["Tenant", "Unit", "Due", "Oldest due"]} minWidth="28rem">
                {topDuesOrder.sorted.length === 0 ? <TableMessage colSpan={4}>Nothing outstanding.</TableMessage> : topDuesOrder.sorted.map((r) => (
                  <tr key={r.leaseId} draggable onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; e.dataTransfer.setData("text/plain", String(r.leaseId)); topDuesOrder.setDragging(r.leaseId); }}
                    onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); topDuesOrder.drop(r.leaseId); }} onDragEnd={() => topDuesOrder.setDragging(null)}>
                    <Td><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span><Link href={`/admin/rentals/leases/${r.leaseId}`} className="font-medium text-navy hover:underline">{r.tenantName}</Link></Td>
                    <Td className="text-subtle">{r.unitNumber}</Td>
                    <Td className="font-semibold text-amber-700 tabular-nums">{formatPrice(r.outstanding)}</Td>
                    <Td className="whitespace-nowrap">{day(r.oldestDueDate)}</Td>
                  </tr>
                ))}
              </AdminTable>
            </section>
            <section>
              <h2 className="mb-2 text-sm font-bold text-navy">Due in the next 7 days</h2>
              <p className="mb-2 text-xs text-subtle">Drag rows to reorder. Order is saved in this browser.</p>
              <AdminTable head={["Tenant", "Unit", "Due on", "Amount"]} minWidth="28rem">
                {upcomingOrder.sorted.length === 0 ? <TableMessage colSpan={4}>Nothing due this week.</TableMessage> : upcomingOrder.sorted.map((r) => (
                  <tr key={r.invoiceId} draggable onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; e.dataTransfer.setData("text/plain", String(r.invoiceId)); upcomingOrder.setDragging(r.invoiceId); }}
                    onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); upcomingOrder.drop(r.invoiceId); }} onDragEnd={() => upcomingOrder.setDragging(null)}
                    className="cursor-pointer hover:bg-surface" onClick={() => setInvoiceId(r.invoiceId)}>
                    <Td className="font-medium"><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span>{r.tenantName}</Td>
                    <Td className="text-subtle">{r.unitNumber}</Td>
                    <Td className="whitespace-nowrap">{day(r.dueDate)}</Td>
                    <Td className="tabular-nums">{formatPrice(r.balance)}</Td>
                  </tr>
                ))}
              </AdminTable>
            </section>
          </div>

          <AlertList title="Agreements ending in the next 60 days" empty="No agreements end in the next 60 days." rows={d.expiringSoon} verb={(n) => (n === 0 ? "ends today" : `${n} day(s) left`)} />
        </div>
      )}

      {paying && <PaymentDialog onClose={() => setPaying(false)} />}
      {newLease && <LeaseFormDialog onClose={() => setNewLease(false)} />}
      {breakdown && d && (
        <Dialog open onOpenChange={(open) => { if (!open) setBreakdown(null); }}>
          <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-5xl">
            <DialogHeader>
              <DialogTitle>{breakdownTitles[breakdown]}</DialogTitle>
              <DialogDescription>Details and calculation for this dashboard card.</DialogDescription>
            </DialogHeader>
            {breakdown === "deposits" ? <DepositReportDetails /> : <DashboardBreakdownDetails kind={breakdown} dashboard={d} />}
          </DialogContent>
        </Dialog>
      )}
      {invoiceId && <InvoiceDialog id={invoiceId} onClose={() => setInvoiceId(null)} />}
    </>
  );
}

export default function RentalDashboardPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Dashboard />
    </RequireRole>
  );
}
