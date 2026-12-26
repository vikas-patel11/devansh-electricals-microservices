"use client";

import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Plus, Search } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { LeaseFormDialog } from "@/components/admin/rental/forms";
import { day, LeaseStatusBadge, Pills, RK, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Pagination } from "@/components/common/pagination";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { allRentalPages, rentalApi } from "@/lib/api/rental";
import { formatPrice } from "@/lib/utils/format";
import type { LeaseStatus } from "@/types/rental";

type Filter = "ALL" | LeaseStatus;

function Leases() {
  const [status, setStatus] = useState<Filter>("ACTIVE");
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const list = useQuery({
    queryKey: [...RK, "leases", "ordered", status, search],
    queryFn: () => allRentalPages((page) => rentalApi.leases({ status: status === "ALL" ? undefined : status, search: search || undefined, page, size: 100 })),
    placeholderData: keepPreviousData,
  });
  const order = useRowOrder("rental-leases-order", list.data ?? []);
  const visible = order.sorted.slice(page * 20, (page + 1) * 20);
  const totalPages = Math.ceil(order.sorted.length / 20);

  return (
    <>
      <AdminPageHeader
        title="Leases"
        description="Rent agreements: terms, rent, what's due and when each one ends."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/leases", label: "Leases" }]}
        actions={<Button onClick={() => setCreating(true)}><Plus aria-hidden /> New lease</Button>}
      />
      <div className="mb-3 flex flex-wrap items-center gap-3">
        <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
          <label htmlFor="lease-search" className="sr-only">Search leases</label>
          <Input id="lease-search" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} placeholder="Tenant, unit or lease no." className="h-9 w-60 bg-white" />
          <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
        </form>
        <Pills label="Status" value={status} onChange={(s) => { setStatus(s); setPage(0); }} options={[
          { value: "ACTIVE", label: "Active" }, { value: "NOTICE", label: "Under notice" }, { value: "DRAFT", label: "Drafts" },
          { value: "EXPIRED", label: "Ended" }, { value: "TERMINATED", label: "Terminated" }, { value: "RENEWED", label: "Renewed" }, { value: "ALL", label: "All" },
        ]} />
      </div>
      <p className="mb-2 text-xs text-subtle">Drag ⋮⋮ to reorder rows on this page. Order is saved in this browser.</p>
      <AdminTable head={["Lease", "Tenant", "Unit", "Term", "Rent", "Due", "Status"]} minWidth="60rem">
        {list.isLoading ? (
          <TableMessage colSpan={7}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={7}>Could not load leases. Please try again.</TableMessage>
        ) : !visible.length ? (
          <TableMessage colSpan={7}>No leases here.</TableMessage>
        ) : (
          visible.map((l) => (
            <tr key={l.id} draggable={!list.isPlaceholderData} onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; order.setDragging(l.id); }}
              onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); order.drop(l.id); }} onDragEnd={() => order.setDragging(null)}
              className="hover:bg-surface">
              <Td><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span><Link href={`/admin/rentals/leases/${l.id}`} className="font-mono text-xs font-semibold text-navy hover:underline">{l.leaseNumber}</Link></Td>
              <Td className="font-medium">{l.tenantName}</Td>
              <Td>{l.unitNumber} <span className="text-subtle">· {l.propertyName}</span></Td>
              <Td className="text-xs whitespace-nowrap">
                {day(l.startDate)} – {day(l.endDate)}
                {l.daysToExpiry != null && l.daysToExpiry <= 60 && (
                  <span className={l.daysToExpiry < 0 ? "block font-semibold text-error" : "block font-semibold text-amber-700"}>
                    {l.daysToExpiry < 0 ? `ended ${-l.daysToExpiry} days ago` : `${l.daysToExpiry} days left`}
                  </span>
                )}
              </Td>
              <Td className="tabular-nums">{formatPrice(l.monthlyRent)}</Td>
              <Td className="tabular-nums">
                {l.outstanding > 0 ? <span className={l.overdue > 0 ? "font-semibold text-error" : "font-semibold text-amber-700"}>{formatPrice(l.outstanding)}</span> : <span className="text-subtle">—</span>}
              </Td>
              <Td><LeaseStatusBadge status={l.status} /></Td>
            </tr>
          ))
        )}
      </AdminTable>
      <Pagination className="mt-4" page={page} totalPages={totalPages} onPageChange={setPage} />
      {creating && <LeaseFormDialog onClose={() => setCreating(false)} />}
    </>
  );
}

export default function RentalLeasesPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Leases />
    </RequireRole>
  );
}
