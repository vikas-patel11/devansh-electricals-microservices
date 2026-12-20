"use client";

import { MapPin, Pencil, Plus, Star, Trash2 } from "lucide-react";
import { useState } from "react";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { PageTitle } from "@/components/common/section-heading";
import { EmptyState, ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { useAddresses, useAddressMutations } from "@/hooks/use-addresses";
import type { Address } from "@/types/api";
import { AddressFormDialog } from "./address-form-dialog";

export function AddressBook() {
  const { data, isLoading, isError } = useAddresses();
  const { remove, setDefault } = useAddressMutations();
  const [editing, setEditing] = useState<Address | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [deleting, setDeleting] = useState<Address | null>(null);

  const openNew = () => {
    setEditing(null);
    setDialogOpen(true);
  };

  return (
    <div className="space-y-6">
      <PageTitle title="Addresses" description="Saved delivery addresses for faster checkout.">
        <Button onClick={openNew}>
          <Plus aria-hidden /> Add address
        </Button>
      </PageTitle>

      {isLoading ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <Skeleton className="h-40 rounded-xl" />
          <Skeleton className="h-40 rounded-xl" />
        </div>
      ) : isError ? (
        <ErrorState description="Your addresses couldn't be loaded." />
      ) : !data || data.length === 0 ? (
        <EmptyState icon={MapPin} title="No saved addresses" description="Add an address to use it at checkout." action={<Button onClick={openNew}>Add address</Button>} />
      ) : (
        <ul className="grid gap-4 sm:grid-cols-2">
          {data.map((a) => (
            <li key={a.id} className="flex flex-col rounded-xl border border-line bg-white p-5">
              <div className="flex items-start justify-between gap-2">
                <p className="font-semibold text-ink">{a.recipientName}</p>
                <div className="flex gap-1.5">
                  {a.label && <span className="rounded bg-surface px-2 py-0.5 text-xs font-medium text-subtle">{a.label}</span>}
                  {a.default && <span className="rounded bg-navy px-2 py-0.5 text-xs font-semibold text-white">Default</span>}
                </div>
              </div>
              <p className="mt-2 text-sm leading-relaxed text-subtle">
                {a.line1}
                {a.line2 && <>, {a.line2}</>}
                <br />
                {a.city}, {a.state} {a.pincode}
                <br />
                {a.phone}
              </p>
              <div className="mt-auto flex flex-wrap gap-2 pt-4">
                <Button
                  variant="outline"
                  size="sm"
                  onClick={() => {
                    setEditing(a);
                    setDialogOpen(true);
                  }}
                >
                  <Pencil aria-hidden /> Edit
                </Button>
                {!a.default && (
                  <Button variant="outline" size="sm" disabled={setDefault.isPending} onClick={() => setDefault.mutate(a.id)}>
                    <Star aria-hidden /> Make default
                  </Button>
                )}
                <Button variant="ghost" size="sm" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setDeleting(a)}>
                  <Trash2 aria-hidden /> Delete
                </Button>
              </div>
            </li>
          ))}
        </ul>
      )}

      <AddressFormDialog open={dialogOpen} onOpenChange={setDialogOpen} address={editing} />
      <ConfirmDialog
        open={deleting !== null}
        onOpenChange={(o) => !o && setDeleting(null)}
        title="Delete this address?"
        description="Past orders keep their own copy of the address, so they won't change."
        confirmLabel="Delete"
        destructive
        pending={remove.isPending}
        onConfirm={() => deleting && remove.mutate(deleting.id, { onSettled: () => setDeleting(null) })}
      />
    </div>
  );
}
