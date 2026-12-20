"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { Controller, useForm } from "react-hook-form";
import { ColorSelect } from "@/components/admin/color-select";
import { toast } from "sonner";
import { z } from "zod";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Textarea } from "@/components/ui/textarea";
import { adminApi, catalogApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import type { ProductVariant } from "@/types/api";

const optionalNumber = z
  .string()
  .optional()
  .refine((v) => !v || (Number.isFinite(Number(v)) && Number(v) >= 0), "Enter a valid number");

const schema = z
  .object({
    brandId: z.string().min(1, "Choose a brand"),
    sku: z.string().trim().min(1, "SKU is required").max(80),
    price: z.string().refine((v) => Number(v) >= 0.01, "Enter a price of at least ₹0.01"),
    discountPrice: optionalNumber,
    gstPercentage: optionalNumber,
    unit: z.string().trim().min(1, "Unit is required (e.g. coil, piece, box)"),
    size: z.string().trim().max(100).optional(),
    color: z.string().trim().max(60).optional(),
    weight: optionalNumber,
    specifications: z.string().trim().max(1000).optional(),
  })
  .refine((v) => !v.discountPrice || Number(v.discountPrice) <= Number(v.price), {
    path: ["discountPrice"],
    message: "Discount price can't be more than the regular price",
  });
type Values = z.infer<typeof schema>;

const toStr = (n: number | null | undefined) => (n === null || n === undefined ? "" : String(n));
const toNum = (s?: string) => (s && s.trim() !== "" ? Number(s) : null);

export function VariantFormDialog({
  open,
  onOpenChange,
  productId,
  variant,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  productId: number;
  variant?: ProductVariant | null;
  onSaved: () => void;
}) {
  const brands = useQuery({ queryKey: ["admin-brands"], queryFn: catalogApi.brands, enabled: open });
  const form = useForm<Values>({
    resolver: zodResolver(schema),
    values: variant
      ? {
          brandId: String(variant.brandId),
          sku: variant.sku,
          price: String(variant.price),
          discountPrice: toStr(variant.discountPrice),
          gstPercentage: toStr(variant.gstPercentage),
          unit: variant.unit ?? "",
          size: variant.size ?? "",
          color: variant.color ?? "",
          weight: toStr(variant.weight),
          specifications: variant.specifications ?? "",
        }
      : { brandId: "", sku: "", price: "", discountPrice: "", gstPercentage: "18", unit: "", size: "", color: "", weight: "", specifications: "" },
  });

  const save = useMutation({
    mutationFn: (v: Values) => {
      const input = {
        productId,
        brandId: Number(v.brandId),
        sku: v.sku,
        price: Number(v.price),
        discountPrice: toNum(v.discountPrice),
        gstPercentage: toNum(v.gstPercentage),
        unit: v.unit,
        size: v.size || undefined,
        color: v.color || undefined,
        weight: toNum(v.weight),
        specifications: v.specifications || undefined,
      };
      return variant ? adminApi.updateVariant(variant.id, input) : adminApi.createVariant(input);
    },
    onSuccess: () => {
      toast.success(variant ? "Variant updated" : "Variant created — inventory record is being set up");
      onSaved();
      onOpenChange(false);
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });

  const err = form.formState.errors;
  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{variant ? `Edit variant ${variant.sku}` : "New variant"}</DialogTitle>
        </DialogHeader>
        <form onSubmit={form.handleSubmit((v) => save.mutate(v))} className="space-y-4" noValidate>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="v-brand" label="Brand" error={err.brandId?.message}>
              {/* Re-mount once brands arrive: a native <select> can't show the saved brand before its <option> exists. */}
              <NativeSelect key={brands.data ? "loaded" : "loading"} id="v-brand" aria-invalid={!!err.brandId} {...form.register("brandId")}>
                <option value="">{brands.isLoading ? "Loading…" : "Select a brand"}</option>
                {brands.data?.map((b) => (
                  <option key={b.id} value={b.id}>
                    {b.name}
                  </option>
                ))}
              </NativeSelect>
            </Field>
            <Field id="v-sku" label="SKU" error={err.sku?.message} hint="Stored in upper case; must be unique">
              <Input id="v-sku" className="font-mono uppercase" aria-invalid={!!err.sku} {...form.register("sku")} />
            </Field>
            <Field id="v-price" label="Price (₹, before GST)" error={err.price?.message}>
              <Input id="v-price" type="number" step="0.01" min="0" aria-invalid={!!err.price} {...form.register("price")} />
            </Field>
            <Field id="v-discount" label="Discount price (₹)" error={err.discountPrice?.message} hint="Leave empty for no discount">
              <Input id="v-discount" type="number" step="0.01" min="0" aria-invalid={!!err.discountPrice} {...form.register("discountPrice")} />
            </Field>
            <Field id="v-gst" label="GST %" error={err.gstPercentage?.message} hint="Defaults to 18% if empty">
              <Input id="v-gst" type="number" step="0.01" min="0" aria-invalid={!!err.gstPercentage} {...form.register("gstPercentage")} />
            </Field>
            <Field id="v-unit" label="Unit" error={err.unit?.message} hint="coil, piece, box, metre…">
              <Input id="v-unit" aria-invalid={!!err.unit} {...form.register("unit")} />
            </Field>
            <Field id="v-size" label="Size" error={err.size?.message} hint="e.g. 1.5 sq mm, 9W, 1200 mm">
              <Input id="v-size" {...form.register("size")} />
            </Field>
            <Field id="v-color" label="Colour" error={err.color?.message} hint="Shown as a colour swatch to customers">
              <Controller
                control={form.control}
                name="color"
                render={({ field }) => <ColorSelect id="v-color" value={field.value ?? ""} onChange={field.onChange} invalid={!!err.color} />}
              />
            </Field>
            <Field id="v-weight" label="Weight (kg)" error={err.weight?.message}>
              <Input id="v-weight" type="number" step="0.001" min="0" aria-invalid={!!err.weight} {...form.register("weight")} />
            </Field>
          </div>
          <Field id="v-specs" label="Technical specifications" error={err.specifications?.message} hint="e.g. 90 m coil, FR PVC insulated, ISI marked">
            <Textarea id="v-specs" rows={3} {...form.register("specifications")} />
          </Field>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={save.isPending}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save variant
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
