"use client";

import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { Building2, FileSignature, Pencil, PlugZap, Plus, Search, Wrench } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { ElectricityHistoryDialog } from "@/components/admin/rental/electricity-history";
import { LeaseFormDialog, PropertyFormDialog, UnitFormDialog } from "@/components/admin/rental/forms";
import { Pills, RK, UnitStatusBadge, useInvalidateRentals, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { EmptyState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { ApiClientError } from "@/lib/api/client";
import { rentalApi } from "@/lib/api/rental";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";
import { unitTypeLabel } from "@/lib/utils/rental";
import type { RentalProperty, RentalUnit, UnitStatus } from "@/types/rental";

type StatusFilter = "ALL" | UnitStatus;

function Units() {
  const invalidate = useInvalidateRentals();
  const [propertyId, setPropertyId] = useState<number | undefined>();
  const [status, setStatus] = useState<StatusFilter>("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [editingProperty, setEditingProperty] = useState<RentalProperty | "new" | null>(null);
  const [editingUnit, setEditingUnit] = useState<RentalUnit | "new" | null>(null);
  const [leaseFor, setLeaseFor] = useState<number | null>(null);
  const [electricityUnit, setElectricityUnit] = useState<RentalUnit | null>(null);

  const properties = useQuery({ queryKey: [...RK, "properties"], queryFn: rentalApi.properties });
  const units = useQuery({
    queryKey: [...RK, "units", propertyId, status, search],
    queryFn: () => rentalApi.units({ propertyId, status: status === "ALL" ? undefined : status, search: search || undefined, includeInactive: true }),
    placeholderData: keepPreviousData,
  });
  const maintenance = useMutation({
    mutationFn: (u: RentalUnit) => rentalApi.setUnitStatus(u.id, u.status === "MAINTENANCE" ? "VACANT" : "MAINTENANCE"),
    onSuccess: (u) => { invalidate(); toast.success(u.status === "MAINTENANCE" ? `${u.unitNumber} marked under maintenance` : `${u.unitNumber} is available again`); },
    onError: (e) => toast.error(e instanceof ApiClientError ? e.message : "Could not update the unit"),
  });
  const props = properties.data ?? [];
  const order = useRowOrder("rental-units-order", units.data ?? []);

  return (
    <>
      <AdminPageHeader
        title="Properties & units"
        description="Your rental units and owner-used rooms, with their electricity history."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/units", label: "Units" }]}
        actions={
          <>
            <Button variant="outline" onClick={() => setEditingProperty("new")}><Building2 aria-hidden /> Add property</Button>
            <Button onClick={() => setEditingUnit("new")} disabled={props.length === 0}><Plus aria-hidden /> Add unit</Button>
          </>
        }
      />

      {properties.isSuccess && props.length === 0 ? (
        <EmptyState icon={Building2} title="Add your first property" description="Start with the building or complex, then add each gala or shop in it."
          action={<Button onClick={() => setEditingProperty("new")}><Plus aria-hidden /> Add property</Button>} />
      ) : (
        <>
          <section className="mb-4 flex flex-wrap gap-2" aria-label="Properties">
            <button type="button" onClick={() => setPropertyId(undefined)} aria-pressed={propertyId === undefined}
              className={cn("rounded-xl border px-4 py-2 text-left text-sm", propertyId === undefined ? "border-navy bg-navy text-white" : "border-line bg-white")}>
              <span className="block font-semibold">All properties</span>
            </button>
            {props.map((p) => (
              <div key={p.id} className={cn("flex items-stretch rounded-xl border text-sm", propertyId === p.id ? "border-navy bg-navy text-white" : "border-line bg-white", !p.active && "opacity-60")}>
                <button type="button" onClick={() => setPropertyId(p.id)} aria-pressed={propertyId === p.id} className="px-4 py-2 text-left">
                  <span className="block font-semibold">{p.name}</span>
                  <span className={cn("text-xs", propertyId === p.id ? "text-white/70" : "text-subtle")}>{p.occupiedCount}/{p.unitCount} let · {p.category === "COMMERCIAL" ? "Commercial" : "Residential"}{!p.active && " · inactive"}</span>
                </button>
                <button type="button" onClick={() => setEditingProperty(p)} className="border-l border-current/15 px-2.5 opacity-70 hover:opacity-100" aria-label={`Edit ${p.name}`}>
                  <Pencil className="size-3.5" aria-hidden />
                </button>
              </div>
            ))}
          </section>

          <div className="mb-3 flex flex-wrap items-center gap-3">
            <form className="flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); }}>
              <label htmlFor="unit-search" className="sr-only">Search units</label>
              <Input id="unit-search" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} placeholder="Unit no. or property" className="h-9 w-56 bg-white" />
              <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
            </form>
            <Pills label="Status" value={status} onChange={setStatus} options={[
              { value: "ALL", label: "All" }, { value: "OCCUPIED", label: "Occupied" }, { value: "VACANT", label: "Vacant" },
              { value: "NOTICE_PERIOD", label: "Notice" }, { value: "MAINTENANCE", label: "Maintenance" },
              { value: "OWNER_OCCUPIED", label: "Owner use" },
            ]} />
          </div>

          <AdminTable head={["Unit", "Property", "Type / area", "Status", "Tenant", "Rent", ""]} minWidth="56rem">
            {units.isLoading ? (
              <TableMessage colSpan={7}>Loading…</TableMessage>
            ) : !units.data?.length ? (
              <TableMessage colSpan={7}>No units match.</TableMessage>
            ) : (
              order.sorted.map((u) => (
                <tr key={u.id} draggable onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; order.setDragging(u.id); }}
                  onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); order.drop(u.id); }} onDragEnd={() => order.setDragging(null)}
                  className={cn(!u.active && "opacity-60")}>
                  <Td className="font-semibold"><span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span>{u.unitNumber}{u.floor && <span className="block text-xs font-normal text-subtle">{u.floor}</span>}</Td>
                  <Td>{u.propertyName}</Td>
                  <Td className="text-subtle">{unitTypeLabel(u.unitType)}{u.areaSqFt ? ` · ${u.areaSqFt} sq ft` : ""}</Td>
                  <Td>{u.active ? <UnitStatusBadge status={u.status} /> : <span className="text-xs text-subtle">Inactive</span>}</Td>
                  <Td>
                    {u.currentLease ? (
                      <Link href={`/admin/rentals/leases/${u.currentLease.id}`} className="font-medium text-navy hover:underline">{u.currentLease.tenantName}</Link>
                    ) : <span className="text-subtle">—</span>}
                  </Td>
                  <Td className="tabular-nums">
                    {u.currentLease ? formatPrice(u.currentLease.monthlyRent) : u.expectedRent ? <span className="text-subtle">asking {formatPrice(u.expectedRent)}</span> : "—"}
                  </Td>
                  <Td>
                    <div className="flex justify-end gap-1.5">
                      {u.active && !u.currentLease && u.status === "VACANT" && (
                        <Button size="sm" variant="outline" onClick={() => setLeaseFor(u.id)}><FileSignature aria-hidden /> Let out</Button>
                      )}
                      {u.active && !u.currentLease && u.status !== "OWNER_OCCUPIED" && (
                        <Button size="sm" variant="ghost" onClick={() => maintenance.mutate(u)} disabled={maintenance.isPending} title={u.status === "MAINTENANCE" ? "Mark available" : "Mark under maintenance"}>
                          <Wrench aria-hidden /> {u.status === "MAINTENANCE" ? "Available" : "Maintenance"}
                        </Button>
                      )}
                      <Button size="icon-sm" variant="ghost" onClick={() => setElectricityUnit(u)} aria-label={`Electricity history for ${u.unitNumber}`} title="Electricity history"><PlugZap aria-hidden /></Button>
                      <Button size="icon-sm" variant="ghost" onClick={() => setEditingUnit(u)} aria-label={`Edit ${u.unitNumber}`}><Pencil aria-hidden /></Button>
                    </div>
                  </Td>
                </tr>
              ))
            )}
          </AdminTable>
        </>
      )}

      {editingProperty && <PropertyFormDialog property={editingProperty === "new" ? undefined : editingProperty} onClose={() => setEditingProperty(null)} />}
      {editingUnit && <UnitFormDialog unit={editingUnit === "new" ? undefined : editingUnit} properties={props} defaultPropertyId={propertyId} onClose={() => setEditingUnit(null)} />}
      {leaseFor && <LeaseFormDialog presetUnitId={leaseFor} onClose={() => setLeaseFor(null)} />}
      {electricityUnit && <ElectricityHistoryDialog unit={electricityUnit} onClose={() => setElectricityUnit(null)} />}
    </>
  );
}

export default function RentalUnitsPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Units />
    </RequireRole>
  );
}
