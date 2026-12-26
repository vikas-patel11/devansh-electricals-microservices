"use client";

import { keepPreviousData, useMutation, useQuery } from "@tanstack/react-query";
import { ExternalLink, FilePlus2, Pencil, Plus, Search, Trash2 } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { DocumentFormDialog, TenantFormDialog } from "@/components/admin/rental/forms";
import { day, LeaseStatusBadge, RK, useInvalidateRentals, useRowOrder } from "@/components/admin/rental/shared";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { rentalApi } from "@/lib/api/rental";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";
import { DOCUMENT_TYPES } from "@/lib/utils/rental";
import type { Tenant, TenantDocument } from "@/types/rental";

function TenantDialog({ id, onClose }: { id: number; onClose: () => void }) {
  const invalidate = useInvalidateRentals();
  const [editing, setEditing] = useState(false);
  const [doc, setDoc] = useState<TenantDocument | "new" | null>(null);
  const [removing, setRemoving] = useState<TenantDocument | null>(null);
  const tenant = useQuery({ queryKey: [...RK, "tenant", id], queryFn: () => rentalApi.tenant(id) });
  const docs = useQuery({ queryKey: [...RK, "tenant", id, "docs"], queryFn: () => rentalApi.documents(id) });
  const leases = useQuery({ queryKey: [...RK, "leases", "tenant", id], queryFn: () => rentalApi.leases({ tenantId: id, size: 50 }) });
  const remove = useMutation({
    mutationFn: (d: TenantDocument) => rentalApi.deleteDocument(id, d.id),
    onSuccess: () => { invalidate(); setRemoving(null); toast.success("Document removed"); },
  });
  const t = tenant.data;

  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{t?.name ?? "…"}</DialogTitle>
          <DialogDescription>
            {t ? [t.contactPerson, t.phone, t.email, t.pan && `PAN ${t.pan}`, t.gstin && `GSTIN ${t.gstin}`].filter(Boolean).join(" · ") || "No contact details" : "Loading…"}
          </DialogDescription>
        </DialogHeader>
        {t && (
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-lg bg-surface px-4 py-3">
            <div>
              <p className="text-xs text-subtle">Total due</p>
              <p className={cn("font-heading text-2xl font-extrabold tabular-nums", t.outstanding > 0 ? "text-amber-700" : "text-navy")}>{formatPrice(t.outstanding)}</p>
            </div>
            <Button variant="outline" onClick={() => setEditing(true)}><Pencil aria-hidden /> Edit</Button>
          </div>
        )}
        {t && !t.email && <p className="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">No email on file: this tenant won&apos;t get invoices, receipts or reminders.</p>}

        <h3 className="text-sm font-bold text-navy">Leases</h3>
        <AdminTable head={["Lease", "Unit", "Term", "Rent", "Status", "Due"]} minWidth="40rem">
          {!leases.data?.content.length ? (
            <TableMessage colSpan={6}>{leases.isLoading ? "Loading…" : "No leases yet."}</TableMessage>
          ) : leases.data.content.map((l) => (
            <tr key={l.id}>
              <Td><Link href={`/admin/rentals/leases/${l.id}`} className="font-mono text-xs text-navy hover:underline">{l.leaseNumber}</Link></Td>
              <Td>{l.unitNumber} <span className="text-subtle">· {l.propertyName}</span></Td>
              <Td className="text-xs whitespace-nowrap">{day(l.startDate)} – {day(l.endDate)}</Td>
              <Td className="tabular-nums">{formatPrice(l.monthlyRent)}</Td>
              <Td><LeaseStatusBadge status={l.status} /></Td>
              <Td className="tabular-nums">{l.outstanding > 0 ? <span className="font-semibold text-amber-700">{formatPrice(l.outstanding)}</span> : "—"}</Td>
            </tr>
          ))}
        </AdminTable>

        <div className="flex items-center justify-between">
          <h3 className="text-sm font-bold text-navy">Documents</h3>
          <Button size="sm" variant="outline" onClick={() => setDoc("new")}><FilePlus2 aria-hidden /> Add document</Button>
        </div>
        {!docs.data?.length ? (
          <p className="rounded-lg border border-dashed border-line px-4 py-6 text-center text-sm text-subtle">
            {docs.isLoading ? "Loading…" : "No documents recorded. Add the agreement, ID and PAN, with links to where the files are kept."}
          </p>
        ) : (
          <ul className="divide-y divide-line rounded-lg border border-line">
            {docs.data.map((d) => (
              <li key={d.id} className="flex flex-wrap items-center justify-between gap-2 px-3 py-2.5 text-sm">
                <div>
                  <p className="font-medium">{d.title} <span className="text-xs text-subtle">· {DOCUMENT_TYPES.find((x) => x.value === d.type)?.label}</span></p>
                  <p className="text-xs text-subtle">{[d.documentNumber, d.expiryDate && `expires ${day(d.expiryDate)}`].filter(Boolean).join(" · ") || "—"}</p>
                </div>
                <div className="flex items-center gap-1.5">
                  {d.expired && <StatusBadge label="Expired" tone="danger" />}
                  {d.verified ? <StatusBadge label="Verified" tone="success" /> : <StatusBadge label="Not verified" tone="neutral" />}
                  {d.link && (
                    <a href={d.link} target="_blank" rel="noopener noreferrer" className="inline-flex size-7 items-center justify-center rounded-md hover:bg-surface" aria-label={`Open ${d.title}`}>
                      <ExternalLink className="size-3.5" aria-hidden />
                    </a>
                  )}
                  <Button size="icon-sm" variant="ghost" onClick={() => setDoc(d)} aria-label={`Edit ${d.title}`}><Pencil aria-hidden /></Button>
                  <Button size="icon-sm" variant="ghost" onClick={() => setRemoving(d)} aria-label={`Remove ${d.title}`}><Trash2 aria-hidden /></Button>
                </div>
              </li>
            ))}
          </ul>
        )}

        {editing && t && <TenantFormDialog tenant={t} onClose={() => setEditing(false)} />}
        {doc && <DocumentFormDialog tenantId={id} doc={doc === "new" ? undefined : doc} onClose={() => setDoc(null)} />}
        <ConfirmDialog open={Boolean(removing)} onOpenChange={(o) => !o && setRemoving(null)} title={`Remove ${removing?.title ?? "document"}?`}
          description="Only the record here is removed; the file itself stays wherever it's stored." confirmLabel="Remove" destructive
          pending={remove.isPending} onConfirm={() => removing && remove.mutate(removing)} />
      </DialogContent>
    </Dialog>
  );
}

function Tenants() {
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);
  const [viewing, setViewing] = useState<number | null>(null);
  const list = useQuery({
    queryKey: [...RK, "tenants", "ordered", search],
    queryFn: async () => {
      const first = await rentalApi.tenants({ search: search || undefined, includeInactive: true, page: 0, size: 100 });
      const rest = await Promise.all(Array.from({ length: Math.max(0, first.totalPages - 1) }, (_, index) =>
        rentalApi.tenants({ search: search || undefined, includeInactive: true, page: index + 1, size: 100 })));
      return [...first.content, ...rest.flatMap((p) => p.content)];
    },
    placeholderData: keepPreviousData,
  });
  const order = useRowOrder("rental-tenants-order", list.data ?? []);
  const totalPages = Math.ceil(order.sorted.length / 20);
  const visible = order.sorted.slice(page * 20, (page + 1) * 20);

  return (
    <>
      <AdminPageHeader
        title="Tenants"
        description="Tenant details, KYC documents, their leases and what they owe."
        crumbs={[{ href: "/admin/rentals", label: "Rentals" }, { href: "/admin/rentals/tenants", label: "Tenants" }]}
        actions={<Button onClick={() => setCreating(true)}><Plus aria-hidden /> Add tenant</Button>}
      />
      <form className="mb-3 flex gap-2" role="search" onSubmit={(e) => { e.preventDefault(); setSearch(searchInput.trim()); setPage(0); }}>
        <label htmlFor="tenant-search" className="sr-only">Search tenants</label>
        <Input id="tenant-search" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} placeholder="Name, phone or GSTIN" className="h-9 w-64 bg-white" />
        <Button type="submit" variant="outline" size="lg"><Search aria-hidden /> Search</Button>
      </form>
      <AdminTable head={["Tenant", "Phone", "Email", "Leases", "Due"]} minWidth="44rem">
        {list.isLoading ? (
          <TableMessage colSpan={5}>Loading…</TableMessage>
        ) : !visible.length ? (
          <TableMessage colSpan={5}>{search ? "No tenants match." : "No tenants yet."}</TableMessage>
        ) : (
          visible.map((t: Tenant) => (
            <tr key={t.id} draggable onDragStart={(e) => { e.dataTransfer.effectAllowed = "move"; order.setDragging(t.id); }}
              onDragOver={(e) => e.preventDefault()} onDrop={(e) => { e.preventDefault(); order.drop(t.id); }} onDragEnd={() => order.setDragging(null)}
              className={cn("cursor-pointer hover:bg-surface", !t.active && "opacity-60")} onClick={() => setViewing(t.id)}>
              <Td>
                <span aria-hidden className="mr-2 cursor-grab text-subtle">⋮⋮</span>
                <button type="button" className="text-left font-semibold text-navy hover:underline" onClick={() => setViewing(t.id)}>{t.name}</button>
                {t.contactPerson && <span className="block text-xs text-subtle">{t.contactPerson}</span>}
              </Td>
              <Td>{t.phone ?? "—"}</Td>
              <Td className="text-subtle">{t.email ?? <span className="text-amber-700">missing</span>}</Td>
              <Td>{t.runningLeases > 0 ? `${t.runningLeases} running` : t.active ? "—" : "Inactive"}</Td>
              <Td className="tabular-nums">{t.outstanding > 0 ? <span className="font-semibold text-amber-700">{formatPrice(t.outstanding)}</span> : <span className="text-subtle">Settled</span>}</Td>
            </tr>
          ))
        )}
      </AdminTable>
      <Pagination className="mt-4" page={page} totalPages={totalPages} onPageChange={setPage} />
      {creating && <TenantFormDialog onClose={() => setCreating(false)} onSaved={(t) => setViewing(t.id)} />}
      {viewing && <TenantDialog id={viewing} onClose={() => setViewing(null)} />}
    </>
  );
}

export default function RentalTenantsPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <Tenants />
    </RequireRole>
  );
}
