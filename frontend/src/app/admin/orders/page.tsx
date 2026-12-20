import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminOrders } from "@/components/admin/lists";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = { title: "Orders" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-96 rounded-xl" />}>
      <AdminOrders />
    </Suspense>
  );
}
