import type { Metadata } from "next";
import { Suspense } from "react";
import { ForgotPasswordForm } from "@/components/account/auth-forms";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = {
  title: "Forgot password",
  description: "Reset your Devansh Electricals password.",
  robots: { index: false },
};

export default function Page() {
  return (
    // Reads the query string (useSearchParams) → client form renders inside a boundary.
    <Suspense fallback={<Skeleton className="h-96 w-full" />}>
      <ForgotPasswordForm />
    </Suspense>
  );
}
