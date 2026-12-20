import type { Metadata } from "next";
import { Suspense } from "react";
import { AdminNotifications } from "@/components/admin/lists";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = { title: "Notifications" };

export default function Page() {
  return (
    <Suspense fallback={<Skeleton className="h-96 rounded-xl" />}>
      <AdminNotifications />
    </Suspense>
  );
}
