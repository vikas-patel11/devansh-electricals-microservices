"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { BadgeCheck, Loader2 } from "lucide-react";
import { useEffect } from "react";
import { useForm } from "react-hook-form";
import { toast } from "sonner";
import type { z } from "zod";
import { Field } from "@/components/common/form-controls";
import { PageTitle } from "@/components/common/section-heading";
import { ErrorState } from "@/components/common/states";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { profileApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { profileSchema } from "@/lib/validations/auth";

type Values = z.infer<typeof profileSchema>;

export function ProfileForm() {
  const qc = useQueryClient();
  const profile = useQuery({ queryKey: ["profile"], queryFn: profileApi.get });
  const form = useForm<Values>({ resolver: zodResolver(profileSchema), defaultValues: { firstName: "", lastName: "", mobile: "" } });

  useEffect(() => {
    if (profile.data) form.reset({ firstName: profile.data.firstName, lastName: profile.data.lastName, mobile: profile.data.mobile });
  }, [profile.data, form]);

  const save = useMutation({
    mutationFn: profileApi.update,
    onSuccess: (p) => {
      qc.setQueryData(["profile"], p);
      form.reset({ firstName: p.firstName, lastName: p.lastName, mobile: p.mobile });
      toast.success("Profile updated");
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });

  if (profile.isLoading) return <Skeleton className="h-80 rounded-xl" />;
  if (profile.isError || !profile.data) return <ErrorState description="Your profile couldn't be loaded." />;

  const err = form.formState.errors;
  return (
    <div className="space-y-6">
      <PageTitle title="Profile" description="Your personal details." />
      <div className="rounded-xl border border-line bg-white p-5 sm:p-6">
        <div className="mb-6 flex flex-wrap items-center gap-3 border-b border-line pb-5">
          <div>
            <p className="text-xs text-subtle">Email</p>
            <p className="font-semibold text-ink">{profile.data.email}</p>
          </div>
          {profile.data.emailVerified && (
            <span className="inline-flex items-center gap-1 rounded-full bg-green-50 px-2.5 py-0.5 text-xs font-semibold text-success ring-1 ring-green-200">
              <BadgeCheck className="size-3.5" aria-hidden /> Verified
            </span>
          )}
        </div>
        <form onSubmit={form.handleSubmit((v) => save.mutate(v))} className="grid gap-5 sm:grid-cols-2" noValidate>
          <Field id="firstName" label="First name" error={err.firstName?.message}>
            <Input id="firstName" className="h-10" aria-invalid={!!err.firstName} {...form.register("firstName")} />
          </Field>
          <Field id="lastName" label="Last name" error={err.lastName?.message}>
            <Input id="lastName" className="h-10" aria-invalid={!!err.lastName} {...form.register("lastName")} />
          </Field>
          <Field id="mobile" label="Mobile number" error={err.mobile?.message}>
            <Input id="mobile" type="tel" inputMode="numeric" maxLength={10} className="h-10" aria-invalid={!!err.mobile} {...form.register("mobile")} />
          </Field>
          <div className="flex items-end sm:col-span-2">
            <Button type="submit" size="lg" disabled={save.isPending || !form.formState.isDirty}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save changes
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
