"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Loader2, Pencil, Plus, Trash2 } from "lucide-react";
import Image from "next/image";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { z } from "zod";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { Field } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatDate } from "@/lib/utils/format";
import { AdminPageHeader, RequireRole } from "./admin-shell";
import { AdminTable, TableMessage, Td } from "./table";
import { IMAGE_REF_MESSAGE, isImageRef } from "@/lib/validations/image";

const schema = z.object({
  name: z.string().trim().min(1, "Name is required").max(120),
  description: z.string().trim().max(500).optional(),
  // Either a full URL, or a file in /public served from the site itself (e.g. /images/havells-logo.png).
  image: z
    .string()
    .trim()
    .optional()
    .refine((v) => !v || isImageRef(v), IMAGE_REF_MESSAGE),
});
type Values = z.infer<typeof schema>;

interface Entity {
  id: number;
  name: string;
  description: string | null;
  createdAt: string;
}

/**
 * Shared CRUD screen for Categories and Brands (same shape: name, description, one image URL).
 * The list comes from the public endpoint, which returns ACTIVE entities only — Product
 * Service has no admin list that includes deactivated ones.
 */
export function NamedEntityAdmin<T extends Entity>({
  noun,
  plural,
  queryKey,
  list,
  imageOf,
  imageLabel,
  create,
  update,
  deactivate,
}: {
  noun: string;
  plural: string;
  queryKey: string;
  list: () => Promise<T[]>;
  imageOf: (e: T) => string | null;
  imageLabel: string;
  create: (v: { name: string; description?: string; image?: string }) => Promise<unknown>;
  update: (id: number, v: { name: string; description?: string; image?: string }) => Promise<unknown>;
  deactivate: (id: number) => Promise<unknown>;
}) {
  const qc = useQueryClient();
  const query = useQuery({ queryKey: [queryKey], queryFn: list });
  const [editing, setEditing] = useState<T | null>(null);
  const [dialogOpen, setDialogOpen] = useState(false);
  const [removing, setRemoving] = useState<T | null>(null);
  const form = useForm<Values>({ resolver: zodResolver(schema), defaultValues: { name: "", description: "", image: "" } });

  // Reset the form when the dialog is opened (not in an effect: `imageOf` is an
  // inline prop, so an effect depending on it would reset on every keystroke).
  const openFor = (entity: T | null) => {
    setEditing(entity);
    form.reset(entity ? { name: entity.name, description: entity.description ?? "", image: imageOf(entity) ?? "" } : { name: "", description: "", image: "" });
    setDialogOpen(true);
  };

  const refresh = () => qc.invalidateQueries({ queryKey: [queryKey] });

  const save = useMutation({
    mutationFn: (v: Values) => {
      const payload = { name: v.name, description: v.description || undefined, image: v.image || undefined };
      return editing ? update(editing.id, payload) : create(payload);
    },
    onSuccess: () => {
      toast.success(`${noun} ${editing ? "updated" : "created"}`);
      setDialogOpen(false);
      refresh();
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });

  const remove = useMutation({
    mutationFn: (id: number) => deactivate(id),
    onSuccess: () => {
      toast.success(`${noun} deactivated`);
      refresh();
    },
    onError: (e) => applyServerErrors(e),
    onSettled: () => setRemoving(null),
  });

  const err = form.formState.errors;

  return (
    <RequireRole roles={["ADMIN"]}>
      <AdminPageHeader
        title={plural}
        description={`Active ${plural.toLowerCase()} shown in the storefront.`}
        crumbs={[{ href: `/admin/${plural.toLowerCase()}`, label: plural }]}
        actions={
          <Button onClick={() => openFor(null)}>
            <Plus aria-hidden /> New {noun.toLowerCase()}
          </Button>
        }
      />

      <AdminTable head={["", "Name", "Description", "Created", ""]}>
        {query.isLoading ? (
          <TableMessage colSpan={5}>Loading…</TableMessage>
        ) : query.isError ? (
          <TableMessage colSpan={5}>Couldn&apos;t load {plural.toLowerCase()}.</TableMessage>
        ) : !query.data?.length ? (
          <TableMessage colSpan={5}>No {plural.toLowerCase()} yet. Create the first one.</TableMessage>
        ) : (
          query.data.map((e) => (
            <tr key={e.id} className="hover:bg-surface/60">
              <Td className="w-14">
                <span className="relative block size-10 overflow-hidden rounded-md bg-surface">
                  {imageOf(e) && <Image src={imageOf(e) as string} alt="" fill sizes="40px" className="object-contain p-1" />}
                </span>
              </Td>
              <Td className="font-semibold text-ink">{e.name}</Td>
              <Td className="max-w-md truncate text-subtle">{e.description ?? "—"}</Td>
              <Td className="whitespace-nowrap text-subtle">{formatDate(e.createdAt)}</Td>
              <Td className="text-right whitespace-nowrap">
                <Button variant="ghost" size="sm" onClick={() => openFor(e)}>
                  <Pencil aria-hidden /> Edit
                </Button>
                <Button variant="ghost" size="sm" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setRemoving(e)}>
                  <Trash2 aria-hidden /> Deactivate
                </Button>
              </Td>
            </tr>
          ))
        )}
      </AdminTable>

      <Dialog open={dialogOpen} onOpenChange={setDialogOpen}>
        <DialogContent className="sm:max-w-lg">
          <DialogHeader>
            <DialogTitle className="font-heading text-navy">{editing ? `Edit ${noun.toLowerCase()}` : `New ${noun.toLowerCase()}`}</DialogTitle>
          </DialogHeader>
          <form onSubmit={form.handleSubmit((v) => save.mutate(v))} className="space-y-4" noValidate>
            <Field id="name" label="Name" error={err.name?.message}>
              <Input id="name" aria-invalid={!!err.name} {...form.register("name")} />
            </Field>
            <Field id="description" label="Description" error={err.description?.message}>
              <Textarea id="description" rows={3} {...form.register("description")} />
            </Field>
            <Field id="image" label={imageLabel} error={err.image?.message} hint="Optional. A hosted image URL, or a file in public/images, e.g. /images/havells-logo.png">
              <Input id="image" type="text" inputMode="url" placeholder="https://… or /images/…" aria-invalid={!!err.image} {...form.register("image")} />
            </Field>
            <div className="flex justify-end gap-2 pt-2">
              <Button type="button" variant="outline" onClick={() => setDialogOpen(false)}>
                Cancel
              </Button>
              <Button type="submit" disabled={save.isPending}>
                {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      <ConfirmDialog
        open={removing !== null}
        onOpenChange={(o) => !o && setRemoving(null)}
        title={`Deactivate “${removing?.name}”?`}
        description={`It will be hidden from the storefront. This is a soft delete — existing products and orders are not affected.`}
        confirmLabel="Deactivate"
        destructive
        pending={remove.isPending}
        onConfirm={() => removing && remove.mutate(removing.id)}
      />
    </RequireRole>
  );
}
