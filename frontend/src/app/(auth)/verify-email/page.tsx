import type { Metadata } from "next";
import { Suspense } from "react";
import { VerifyEmail } from "@/components/account/auth-forms";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = {
  title: "Verify email",
  description: "Verify your Devansh Electricals account email.",
  robots: { index: false },
};

export default function Page() {
  return (
    // Reads the query string (useSearchParams) → client form renders inside a boundary.
    <Suspense fallback={<Skeleton className="h-96 w-full" />}>
      <VerifyEmail />
    </Suspense>
  );
}
