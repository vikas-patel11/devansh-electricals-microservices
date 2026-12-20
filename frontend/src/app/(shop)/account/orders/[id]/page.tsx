import type { Metadata } from "next";
import { notFound } from "next/navigation";
import { Suspense } from "react";
import { OrderDetail } from "@/components/account/order-detail";
import { Skeleton } from "@/components/ui/skeleton";

export const metadata: Metadata = { title: "Order details" };

async function Detail({ params }: { params: PageProps<"/account/orders/[id]">["params"] }) {
  const id = Number((await params).id);
  if (!Number.isInteger(id) || id <= 0) notFound();
  return <OrderDetail orderId={id} />;
}

export default function OrderPage({ params }: PageProps<"/account/orders/[id]">) {
  return (
    <Suspense fallback={<Skeleton className="h-[32rem] rounded-xl" />}>
      <Detail params={params} />
    </Suspense>
  );
}
