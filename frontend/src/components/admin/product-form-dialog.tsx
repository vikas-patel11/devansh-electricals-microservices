"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import { z } from "zod";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { adminApi, catalogApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { isImageRef } from "@/lib/validations/image";
import type { Product } from "@/types/api";

const schema = z.object({
  name: z.string().trim().min(1, "Name is required").max(160),
  description: z.string().trim().max(2000).optional(),
  categoryId: z.string().min(1, "Choose a category"),
  imageUrls: z
    .string()
    .optional()
    .refine(
      (v) => !v || v.split("\n").map((s) => s.trim()).filter(Boolean).every(isImageRef),
      "Each line must be a full image URL (https://…) or a site path like /images/…",
    ),
});
type Values = z.infer<typeof schema>;

export function ProductFormDialog({
  open,
  onOpenChange,
  product,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  product?: Product | null;
  onSaved: (product: Product) => void;
}) {
  const categories = useQuery({ queryKey: ["admin-categories"], queryFn: catalogApi.categories, enabled: open });
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    values: product
      ? { name: product.name, description: product.description ?? "", categoryId: String(product.categoryId), imageUrls: (product.imageUrls ?? []).join("\n") }
      : { name: "", description: "", categoryId: "", imageUrls: "" },
  });

  const save = useMutation({
    mutationFn: (v: Values) => {
      const input = {
        name: v.name,
        description: v.description || undefined,
        categoryId: Number(v.categoryId),
        imageUrls: (v.imageUrls ?? "").split("\n").map((s) => s.trim()).filter(Boolean),
      };
      return product ? adminApi.updateProduct(product.id, input) : adminApi.createProduct(input);
    },
    onSuccess: (p) => {
      toast.success(product ? "Product updated" : "Product created");
      onSaved(p);
      onOpenChange(false);
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });

  const err = form.formState.errors;
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{product ? "Edit product" : "New product"}</DialogTitle>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((v) => save.mutate(v))} className="space-y-4" noValidate>
          <Field id="p-name" label="Product name" error={err.name?.message} hint="e.g. FR House Wire — brand-specific options are added as variants">
            <Input id="p-name" aria-invalid={!!err.name} {...form.register("name")} />
          </Field>
          <Field id="p-category" label="Category" error={err.categoryId?.message}>
            <NativeSelect id="p-category" aria-invalid={!!err.categoryId} {...form.register("categoryId")}>
              <option value="">{categories.isLoading ? "Loading…" : "Select a category"}</option>
              {categories.data?.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </NativeSelect>
          </Field>
          <Field id="p-description" label="Description" error={err.description?.message}>
            <Textarea id="p-description" rows={4} {...form.register("description")} />
          </Field>
          <Field id="p-images" label="Image URLs" error={err.imageUrls?.message} hint="One per line: a full URL or a file in public/images (e.g. /images/…). The first image is the main photo.">
            <Textarea id="p-images" rows={3} className="font-mono text-xs" placeholder="https://… or /images/…" {...form.register("imageUrls")} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={save.isPending}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save product
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
