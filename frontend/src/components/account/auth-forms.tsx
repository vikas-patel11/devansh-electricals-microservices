"use client";

import { zodResolver } from "@hookform/resolvers/zod";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { CheckCircle2, Loader2, MailCheck, XCircle } from "lucide-react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { useForm, useWatch } from "react-hook-form";
import { toast } from "sonner";
import type { z } from "zod";
import { Field } from "@/components/common/form-controls";
import { Button, buttonVariants } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { PasswordInput } from "@/components/ui/password-input";
import { authApi } from "@/lib/api/endpoints";
import { ApiClientError } from "@/lib/api/client";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { forgotSchema, loginSchema, registerSchema, resetSchema, safeNext } from "@/lib/validations/auth";
import { sessionKey } from "@/hooks/use-session";
import { cn } from "@/lib/utils";

const inputCls = "h-11 bg-white";

function Heading({ title, subtitle }: { title: string; subtitle: string }) {
  return (
    <div className="mb-8">
      <h1 className="text-3xl font-extrabold text-navy">{title}</h1>
      <p className="mt-2 text-sm text-subtle">{subtitle}</p>
    </div>
  );
}

// ───────────────────────────────────────────────────────────────── Login
export function LoginForm() {
  const router = useRouter();
  const params = useSearchParams();
  const queryClient = useQueryClient();
  const next = safeNext(params.get("next"));
  const [unverified, setUnverified] = useState(false);

  const form = useForm<z.infer<typeof loginSchema>>({ resolver: zodResolver(loginSchema), defaultValues: { identifier: "", password: "" } });
  const login = useMutation({
    mutationFn: (v: z.infer<typeof loginSchema>) => authApi.login(v.identifier, v.password),
    onSuccess: (user) => {
      queryClient.setQueryData(sessionKey, user);
      toast.success(`Welcome back, ${user.firstName}`);
      const isStaff = user.role === "ADMIN" || user.role === "SELLER";
      router.replace(next === "/" && isStaff ? "/admin" : next);
      router.refresh();
    },
    onError: (e) => {
      setUnverified(e instanceof ApiClientError && /not verified/i.test(e.message));
      form.setError("root", { message: e instanceof ApiClientError ? e.message : "Sign-in failed. Please try again." });
    },
  });

  const identifier = useWatch({ control: form.control, name: "identifier" });
  const resend = useMutation({
    mutationFn: () => authApi.resendVerification(identifier),
    onSuccess: () => toast.success("Verification email sent. Check your inbox."),
    onError: (e) => applyServerErrors(e),
  });

  return (
    <>
      <Heading title="Sign in" subtitle="Welcome back. Sign in with your email or mobile number." />
      <form onSubmit={form.handleSubmit((v) => login.mutate(v))} className="space-y-5" noValidate>
        <Field id="identifier" label="Email or mobile number" error={form.formState.errors.identifier?.message}>
          <Input id="identifier" autoComplete="username" className={inputCls} aria-invalid={!!form.formState.errors.identifier} {...form.register("identifier")} />
        </Field>
        <Field id="password" label="Password" error={form.formState.errors.password?.message}>
          <PasswordInput id="password" autoComplete="current-password" className={inputCls} aria-invalid={!!form.formState.errors.password} {...form.register("password")} />
        </Field>
        <div className="flex justify-end">
          <Link href="/forgot-password" className="text-sm font-medium text-navy hover:underline">
            Forgot password?
          </Link>
        </div>
        {form.formState.errors.root && (
          <div role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-error ring-1 ring-red-200">
            {form.formState.errors.root.message}
            {unverified && identifier.includes("@") && (
              <button type="button" onClick={() => resend.mutate()} disabled={resend.isPending} className="mt-1 block font-semibold underline">
                {resend.isPending ? "Sending…" : "Resend verification email"}
              </button>
            )}
          </div>
        )}
        <Button type="submit" variant="default" size="xl" className="w-full" disabled={login.isPending}>
          {login.isPending && <Loader2 className="animate-spin" aria-hidden />} Sign in
        </Button>
      </form>
      <p className="mt-8 text-center text-sm text-subtle">
        New to Devansh Electricals?{" "}
        <Link href="/register" className="font-semibold text-navy hover:underline">
          Create an account
        </Link>
      </p>
    </>
  );
}

// ───────────────────────────────────────────────────────────────── Register
export function RegisterForm() {
  const [registeredEmail, setRegisteredEmail] = useState<string | null>(null);
  const form = useForm<z.infer<typeof registerSchema>>({
    resolver: zodResolver(registerSchema),
    defaultValues: { firstName: "", lastName: "", email: "", mobile: "", password: "", confirmPassword: "" },
  });
  const register = useMutation({
    mutationFn: (v: z.infer<typeof registerSchema>) =>
      authApi.register({ firstName: v.firstName, lastName: v.lastName, email: v.email, mobile: v.mobile, password: v.password }),
    onSuccess: (_, v) => setRegisteredEmail(v.email),
    onError: (e) => {
      const msg = applyServerErrors(e, form.setError);
      form.setError("root", { message: msg });
    },
  });

  if (registeredEmail) {
    return (
      <div className="text-center">
        <div className="mx-auto flex size-14 items-center justify-center rounded-full bg-green-50 text-success ring-1 ring-green-200">
          <MailCheck className="size-7" aria-hidden />
        </div>
        <h1 className="mt-6 text-2xl font-extrabold text-navy">Check your email</h1>
        <p className="mt-3 text-sm text-subtle">
          We sent a verification link to <span className="font-semibold text-ink">{registeredEmail}</span>. Open it to activate your account, then sign in.
        </p>
        <Link href="/login" className={cn(buttonVariants({ size: "xl" }), "mt-8 w-full")}>
          Go to sign in
        </Link>
      </div>
    );
  }

  const err = form.formState.errors;
  return (
    <>
      <Heading title="Create your account" subtitle="Order faster, track deliveries and manage your addresses." />
      <form onSubmit={form.handleSubmit((v) => register.mutate(v))} className="space-y-5" noValidate>
        <div className="grid gap-5 sm:grid-cols-2">
          <Field id="firstName" label="First name" error={err.firstName?.message}>
            <Input id="firstName" autoComplete="given-name" className={inputCls} aria-invalid={!!err.firstName} {...form.register("firstName")} />
          </Field>
          <Field id="lastName" label="Last name" error={err.lastName?.message}>
            <Input id="lastName" autoComplete="family-name" className={inputCls} aria-invalid={!!err.lastName} {...form.register("lastName")} />
          </Field>
        </div>
        <Field id="email" label="Email" error={err.email?.message}>
          <Input id="email" type="email" autoComplete="email" className={inputCls} aria-invalid={!!err.email} {...form.register("email")} />
        </Field>
        <Field id="mobile" label="Mobile number" error={err.mobile?.message} hint="10-digit Indian mobile number">
          <Input id="mobile" type="tel" inputMode="numeric" autoComplete="tel-national" maxLength={10} className={inputCls} aria-invalid={!!err.mobile} {...form.register("mobile")} />
        </Field>
        <div className="grid gap-5 sm:grid-cols-2">
          <Field id="password" label="Password" error={err.password?.message}>
            <PasswordInput id="password" autoComplete="new-password" className={inputCls} aria-invalid={!!err.password} {...form.register("password")} />
          </Field>
          <Field id="confirmPassword" label="Confirm password" error={err.confirmPassword?.message}>
            <PasswordInput id="confirmPassword" autoComplete="new-password" className={inputCls} aria-invalid={!!err.confirmPassword} {...form.register("confirmPassword")} />
          </Field>
        </div>
        {err.root && (
          <p role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-error ring-1 ring-red-200">
            {err.root.message}
          </p>
        )}
        <Button type="submit" variant="cta" size="xl" className="w-full" disabled={register.isPending}>
          {register.isPending && <Loader2 className="animate-spin" aria-hidden />} Create account
        </Button>
      </form>
      <p className="mt-8 text-center text-sm text-subtle">
        Already have an account?{" "}
        <Link href="/login" className="font-semibold text-navy hover:underline">
          Sign in
        </Link>
      </p>
    </>
  );
}

// ───────────────────────────────────────────────────────────────── Verify email
export function VerifyEmail() {
  const token = useSearchParams().get("token");
  const verify = useMutation({ mutationFn: (t: string) => authApi.verifyEmail(t) });
  const started = useRef(false);

  useEffect(() => {
    // Verification tokens are single-use; guard against React's dev double-invoke.
    if (token && !started.current) {
      started.current = true;
      verify.mutate(token);
    }
  }, [token, verify]);

  if (!token) {
    return (
      <Status icon={<XCircle className="size-7" />} tone="error" title="Verification link is incomplete" text="Open the link from your verification email again, or request a new one from the sign-in page." />
    );
  }
  if (verify.isPending || verify.isIdle) {
    return <Status icon={<Loader2 className="size-7 animate-spin" />} tone="info" title="Verifying your email…" text="This only takes a moment." />;
  }
  if (verify.isError) {
    return (
      <Status
        icon={<XCircle className="size-7" />}
        tone="error"
        title="We couldn't verify your email"
        text={verify.error instanceof ApiClientError ? verify.error.message : "The link may have expired. Request a new one from the sign-in page."}
      />
    );
  }
  return <Status icon={<CheckCircle2 className="size-7" />} tone="success" title="Email verified" text="Your account is active. You can sign in now." />;
}

function Status({ icon, tone, title, text }: { icon: ReactNode; tone: "success" | "error" | "info"; title: string; text: string }) {
  return (
    <div className="text-center">
      <div
        className={cn(
          "mx-auto flex size-14 items-center justify-center rounded-full ring-1",
          tone === "success" && "bg-green-50 text-success ring-green-200",
          tone === "error" && "bg-red-50 text-error ring-red-200",
          tone === "info" && "bg-surface text-navy ring-line",
        )}
        aria-hidden
      >
        {icon}
      </div>
      <h1 className="mt-6 text-2xl font-extrabold text-navy">{title}</h1>
      <p className="mt-3 text-sm text-subtle">{text}</p>
      {tone !== "info" && (
        <Link href="/login" className={cn(buttonVariants({ size: "xl" }), "mt-8 w-full")}>
          Go to sign in
        </Link>
      )}
    </div>
  );
}

// ───────────────────────────────────────────────────────────────── Forgot / reset
export function ForgotPasswordForm() {
  const router = useRouter();
  const form = useForm<z.infer<typeof forgotSchema>>({ resolver: zodResolver(forgotSchema), defaultValues: { email: "" } });
  const forgot = useMutation({
    mutationFn: (v: z.infer<typeof forgotSchema>) => authApi.forgotPassword(v.email),
    onSuccess: (_, v) => {
      // The backend answers identically whether or not the account exists (no account enumeration).
      toast.success("If an account exists for that email, a reset code is on its way.");
      router.push(`/reset-password?email=${encodeURIComponent(v.email)}`);
    },
    onError: (e) => applyServerErrors(e, form.setError),
  });
  return (
    <>
      <Heading title="Reset your password" subtitle="Enter your account email and we'll send you a 6-digit reset code." />
      <form onSubmit={form.handleSubmit((v) => forgot.mutate(v))} className="space-y-5" noValidate>
        <Field id="email" label="Email" error={form.formState.errors.email?.message}>
          <Input id="email" type="email" autoComplete="email" className={inputCls} aria-invalid={!!form.formState.errors.email} {...form.register("email")} />
        </Field>
        <Button type="submit" size="xl" className="w-full" disabled={forgot.isPending}>
          {forgot.isPending && <Loader2 className="animate-spin" aria-hidden />} Send reset code
        </Button>
      </form>
      <p className="mt-8 text-center text-sm text-subtle">
        Remembered it?{" "}
        <Link href="/login" className="font-semibold text-navy hover:underline">
          Sign in
        </Link>
      </p>
    </>
  );
}

export function ResetPasswordForm() {
  const router = useRouter();
  const params = useSearchParams();
  const form = useForm<z.infer<typeof resetSchema>>({
    resolver: zodResolver(resetSchema),
    defaultValues: { email: params.get("email") ?? "", otp: "", newPassword: "", confirmPassword: "" },
  });
  const reset = useMutation({
    mutationFn: (v: z.infer<typeof resetSchema>) => authApi.resetPassword({ email: v.email, otp: v.otp, newPassword: v.newPassword }),
    onSuccess: () => {
      toast.success("Password updated. Please sign in with your new password.");
      router.push("/login");
    },
    onError: (e) => {
      const msg = applyServerErrors(e, form.setError);
      form.setError("root", { message: msg });
    },
  });
  const err = form.formState.errors;
  return (
    <>
      <Heading title="Choose a new password" subtitle="Enter the 6-digit code we emailed you. It's valid for 10 minutes." />
      <form onSubmit={form.handleSubmit((v) => reset.mutate(v))} className="space-y-5" noValidate>
        <Field id="email" label="Email" error={err.email?.message}>
          <Input id="email" type="email" autoComplete="email" className={inputCls} aria-invalid={!!err.email} {...form.register("email")} />
        </Field>
        <Field id="otp" label="Reset code" error={err.otp?.message}>
          <Input id="otp" inputMode="numeric" autoComplete="one-time-code" maxLength={6} className={cn(inputCls, "font-mono tracking-[0.4em]")} aria-invalid={!!err.otp} {...form.register("otp")} />
        </Field>
        <div className="grid gap-5 sm:grid-cols-2">
          <Field id="newPassword" label="New password" error={err.newPassword?.message}>
            <PasswordInput id="newPassword" autoComplete="new-password" className={inputCls} aria-invalid={!!err.newPassword} {...form.register("newPassword")} />
          </Field>
          <Field id="confirmPassword" label="Confirm password" error={err.confirmPassword?.message}>
            <PasswordInput id="confirmPassword" autoComplete="new-password" className={inputCls} aria-invalid={!!err.confirmPassword} {...form.register("confirmPassword")} />
          </Field>
        </div>
        {err.root && (
          <p role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-error ring-1 ring-red-200">
            {err.root.message}
          </p>
        )}
        <Button type="submit" size="xl" className="w-full" disabled={reset.isPending}>
          {reset.isPending && <Loader2 className="animate-spin" aria-hidden />} Update password
        </Button>
      </form>
    </>
  );
}
