"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { LeaseStatusBadge, RK, Stat } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { rentalApi } from "@/lib/api/rental";
import { formatPrice } from "@/lib/utils/format";

export function DepositReportDetails() {
  const q = useQuery({ queryKey: [...RK, "report", "deposits"], queryFn: rentalApi.depositReport });
  if (q.isPending) return <p role="status" className="py-4 text-sm text-subtle">Loading deposits…</p>;
  if (q.isError) return <ErrorState description="Could not load the deposit breakdown." action={<Button onClick={() => q.refetch()}>Try again</Button>} />;

  const r = q.data;
  const heldRows = r.rows.filter((row) => row.held !== 0);
  return (
    <>
      <section className="mb-4 grid grid-cols-2 gap-3 md:grid-cols-4">
        <Stat label="Held now" value={formatPrice(r.totalHeld)} />
        <Stat label="Still to collect" value={formatPrice(r.totalPending)} tone="amber" />
        <Stat label="Agreed (running leases)" value={formatPrice(r.totalAgreed)} />
        <Stat label="Refunded" value={formatPrice(r.totalRefunded)} />
      </section>
      <div className="mb-4 rounded-xl border border-line bg-surface p-4 text-sm">
        <h3 className="font-bold text-navy">How deposits held are calculated</h3>
        <p className="mt-1 text-subtle">Each lease&apos;s held balance is money received and transferred in, minus refunds, deductions, forfeitures, rent adjustments and transfers out.</p>
        <p className="mt-2 break-words tabular-nums">
          {heldRows.length === 0 ? formatPrice(0) : heldRows.map((row, index) => (
            <span key={row.leaseId}>
              {index === 0 ? (row.held < 0 ? "− " : "") : (row.held < 0 ? " − " : " + ")}
              {formatPrice(Math.abs(row.held))}
            </span>
          ))}
          {" = "}<strong>{formatPrice(r.totalHeld)}</strong>
        </p>
      </div>
      <AdminTable head={["Tenant", "Unit", "Lease", "Agreed", "Held", "To collect", "Refunded", "Used / deducted"]} minWidth="60rem">
        {!r.rows.length ? <TableMessage colSpan={8}>No deposits recorded.</TableMessage> : r.rows.map((d) => (
          <tr key={d.leaseId}>
            <Td><Link href={`/admin/rentals/leases/${d.leaseId}`} className="font-medium text-navy hover:underline">{d.tenantName}</Link></Td>
            <Td>{d.unitNumber}<span className="block text-xs text-subtle">{d.propertyName}</span></Td>
            <Td><LeaseStatusBadge status={d.leaseStatus} /></Td>
            <Td className="tabular-nums">{formatPrice(d.agreed)}</Td>
            <Td className="font-semibold tabular-nums">{formatPrice(d.held)}</Td>
            <Td className="tabular-nums">{d.pendingToCollect > 0 ? <span className="text-amber-700">{formatPrice(d.pendingToCollect)}</span> : "—"}</Td>
            <Td className="tabular-nums">{d.refunded > 0 ? formatPrice(d.refunded) : "—"}</Td>
            <Td className="tabular-nums">{d.deductedOrAdjusted > 0 ? formatPrice(d.deductedOrAdjusted) : "—"}</Td>
          </tr>
        ))}
      </AdminTable>
      <p className="mt-2 text-xs text-subtle">Select a tenant, then open the Deposit tab to see individual transactions.</p>
    </>
  );
}
