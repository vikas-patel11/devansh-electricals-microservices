"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import type { z } from "zod";
import { Field } from "@/components/common/form-controls";
import { PageTitle } from "@/components/common/section-heading";
import { Button } from "@/components/ui/button";
import { PasswordInput } from "@/components/ui/password-input";
import { profileApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { changePasswordSchema } from "@/lib/validations/auth";

type Values = z.infer<typeof changePasswordSchema>;

export function PasswordForm() {
  const form = useForm<Values>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: "", newPassword: "", confirmPassword: "" },
  });
  const change = useMutation({
    mutationFn: profileApi.changePassword,
    onSuccess: () => {
      form.reset();
      toast.success("Password changed");
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });
  const err = form.formState.errors;
  return (
    <div className="space-y-6">
      <PageTitle title="Password" description="Use at least 8 characters." />
      <form onSubmit={form.handleSubmit((v) => change.mutate(v))} className="max-w-md space-y-5 rounded-xl border border-line bg-white p-5 sm:p-6" noValidate>
        <Field id="currentPassword" label="Current password" error={err.currentPassword?.message}>
          <PasswordInput id="currentPassword" autoComplete="current-password" className="h-10" aria-invalid={!!err.currentPassword} {...form.register("currentPassword")} />
        </Field>
        <Field id="newPassword" label="New password" error={err.newPassword?.message}>
          <PasswordInput id="newPassword" autoComplete="new-password" className="h-10" aria-invalid={!!err.newPassword} {...form.register("newPassword")} />
        </Field>
        <Field id="confirmPassword" label="Confirm new password" error={err.confirmPassword?.message}>
          <PasswordInput id="confirmPassword" autoComplete="new-password" className="h-10" aria-invalid={!!err.confirmPassword} {...form.register("confirmPassword")} />
        </Field>
        <Button type="submit" size="lg" disabled={change.isPending}>
          {change.isPending && <Loader2 className="animate-spin" aria-hidden />} Update password
        </Button>
      </form>
    </div>
  );
}
