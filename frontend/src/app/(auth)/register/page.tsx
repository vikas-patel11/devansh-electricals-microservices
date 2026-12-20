import type { Metadata } from "next";
import { Suspense } from "react";
import { RegisterForm } from "@/components/account/auth-forms";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = {
  title: "Create account",
  description: "Create a Devansh Electricals account to order and track deliveries.",
  robots: { index: false },
};

export default function Page() {
  return (
    // Reads the query string (useSearchParams) → client form renders inside a boundary.
    <Suspense fallback={<Skeleton className="h-96 w-full" />}>
      <RegisterForm />
    </Suspense>
  );
}
