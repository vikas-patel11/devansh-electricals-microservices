import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminPayments } from "@/components/admin/lists";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = { title: "Payments" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-96 rounded-xl" />}>
      <AdminPayments />
    </Suspense>
  );
}
