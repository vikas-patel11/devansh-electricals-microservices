import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminCustomers } from "@/components/admin/lists";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = { title: "Customers" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-96 rounded-xl" />}>
      <AdminCustomers />
    </Suspense>
  );
}
