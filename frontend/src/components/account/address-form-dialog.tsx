"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { Loader2 } from "lucide-react";
import { useEffect } from "react";
import { useForm, useWatch } from "react-hook-form";
import type { z } from "zod";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Checkbox } from "@/components/ui/checkbox";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { useAddressMutations } from "@/hooks/use-addresses";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { addressSchema } from "@/lib/validations/auth";
import type { Address } from "@/types/api";

const STATES = [
  "Andaman and Nicobar Islands", "Andhra Pradesh", "Arunachal Pradesh", "Assam", "Bihar", "Chandigarh", "Chhattisgarh",
  "Dadra and Nagar Haveli and Daman and Diu", "Delhi", "Goa", "Gujarat", "Haryana", "Himachal Pradesh", "Jammu and Kashmir",
  "Jharkhand", "Karnataka", "Kerala", "Ladakh", "Lakshadweep", "Madhya Pradesh", "Maharashtra", "Manipur", "Meghalaya",
  "Mizoram", "Nagaland", "Odisha", "Puducherry", "Punjab", "Rajasthan", "Sikkim", "Tamil Nadu", "Telangana", "Tripura",
  "Uttar Pradesh", "Uttarakhand", "West Bengal",
];

type Values = z.infer<typeof addressSchema>;

const empty: Values = { label: "", recipientName: "", phone: "", line1: "", line2: "", city: "", state: "", pincode: "", makeDefault: false };

export function AddressFormDialog({
  open,
  onOpenChange,
  address,
  onSaved,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  address?: Address | null;
  onSaved?: (address: Address) => void;
}) {
  const { create, update } = useAddressMutations();
  const form = useForm<Values>({ resolver: zodResolver(addressSchema), defaultValues: empty });

  useEffect(() => {
    if (open) {
      form.reset(
        address
          ? {
              label: address.label ?? "",
              recipientName: address.recipientName,
              phone: address.phone,
              line1: address.line1,
              line2: address.line2 ?? "",
              city: address.city,
              state: address.state,
              pincode: address.pincode,
              makeDefault: address.default,
            }
          : empty,
      );
    }
  }, [open, address, form]);

  const makeDefault = useWatch({ control: form.control, name: "makeDefault" });
  const pending = create.isPending || update.isPending;
  const err = form.formState.errors;

  const submit = (v: Values) => {
    const input = { ...v, label: v.label || undefined, line2: v.line2 || undefined, country: "India" };
    const opts = {
      onSuccess: (saved: Address) => {
        onSaved?.(saved);
        onOpenChange(false);
      },
      onError: (e: unknown) => applyServerErrors(e, form.setError),
    };
    if (address) update.mutate({ id: address.id, input }, opts);
    else create.mutate(input, opts);
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{address ? "Edit address" : "Add a delivery address"}</DialogTitle>
        </DialogHeader>
        <form onSubmit={form.handleSubmit(submit)} className="space-y-4" noValidate>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field id="recipientName" label="Full name" error={err.recipientName?.message}>
              <Input id="recipientName" autoComplete="name" aria-invalid={!!err.recipientName} {...form.register("recipientName")} />
            </Field>
            <Field id="phone" label="Mobile number" error={err.phone?.message}>
              <Input id="phone" type="tel" inputMode="numeric" maxLength={10} autoComplete="tel-national" aria-invalid={!!err.phone} {...form.register("phone")} />
            </Field>
          </div>
          <Field id="line1" label="Address line 1" error={err.line1?.message} hint="House / shop no., building, street">
            <Input id="line1" autoComplete="address-line1" aria-invalid={!!err.line1} {...form.register("line1")} />
          </Field>
          <Field id="line2" label="Address line 2 (optional)" error={err.line2?.message} hint="Area, landmark">
            <Input id="line2" autoComplete="address-line2" {...form.register("line2")} />
          </Field>
          <div className="grid gap-4 sm:grid-cols-3">
            <Field id="city" label="City" error={err.city?.message}>
              <Input id="city" autoComplete="address-level2" aria-invalid={!!err.city} {...form.register("city")} />
            </Field>
            <Field id="state" label="State" error={err.state?.message}>
              <NativeSelect id="state" aria-invalid={!!err.state} {...form.register("state")}>
                <option value="">Select</option>
                {STATES.map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </NativeSelect>
            </Field>
            <Field id="pincode" label="PIN code" error={err.pincode?.message}>
              <Input id="pincode" inputMode="numeric" maxLength={6} autoComplete="postal-code" aria-invalid={!!err.pincode} {...form.register("pincode")} />
            </Field>
          </div>
          <Field id="label" label="Label (optional)" hint="e.g. Home, Shop, Site office">
            <Input id="label" {...form.register("label")} />
          </Field>
          <label className="flex items-center gap-2.5 text-sm text-ink">
            <Checkbox checked={makeDefault} onCheckedChange={(v) => form.setValue("makeDefault", Boolean(v))} />
            Use as my default address
          </label>
          <div className="flex justify-end gap-2 pt-2">
            <Button type="button" variant="outline" size="lg" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" size="lg" disabled={pending}>
              {pending && <Loader2 className="animate-spin" aria-hidden />} Save address
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
