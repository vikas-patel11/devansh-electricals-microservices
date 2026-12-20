import { notFound } from "next/navigation";
import { Suspense } from "react";
import { AdminOrderDetail } from "@/components/admin/admin-order-detail";
import { Skeleton } from "@/components/ui/skeleton";

async function Detail({ params }: { params: PageProps<"/admin/orders/[id]">["params"] }) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id <= 0) notFound();
  return <AdminOrderDetail orderId={id} />;
}

export default function AdminOrderPage({ params }: PageProps<"/admin/orders/[id]">) {
  return (
    <Suspense fallback={<Skeleton className="h-[32rem] rounded-xl" />}>
      <Detail params={params} />
    </Suspense>
  );
}
