"use client";

import { useQuery } from "@tanstack/react-query";
import { ChevronRight, Package } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { Pagination } from "@/components/common/pagination";
import { PageTitle } from "@/components/common/section-heading";
import { EmptyState, ErrorState } from "@/components/common/states";
import { buttonVariants } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { orderApi } from "@/lib/api/endpoints";
import { formatDate, formatPrice } from "@/lib/utils/format";
import { OrderStatusBadge } from "./order-parts";

export function OrderList() {
  const [page, setPage] = useState(0);
  const { data, isLoading, isError } = useQuery({
    queryKey: ["orders", page],
    queryFn: () => orderApi.list(page, 10),
    placeholderData: (prev) => prev,
  });

  return (
    <div className="space-y-6">
      <PageTitle title="My orders" description="Track deliveries and view past purchases." />
      {isLoading ? (
        <div className="space-y-3">
          {Array.from({ length: 4 }, (_, i) => (
            <Skeleton key={i} className="h-20 rounded-xl" />
          ))}
        </div>
      ) : isError ? (
        <ErrorState description="Your orders couldn't be loaded." />
      ) : !data || data.content.length === 0 ? (
        <EmptyState
          icon={Package}
          title="No orders yet"
          description="When you place an order, it'll appear here with live tracking."
          action={
            <Link href="/products" className={buttonVariants({ variant: "cta", size: "lg" })}>
              Start shopping
            </Link>
          }
        />
      ) : (
        <>
          <ul className="divide-y divide-line overflow-hidden rounded-xl border border-line bg-white">
            {data.content.map((o) => (
              <li key={o.id}>
                <Link href={`/account/orders/${o.id}`} className="flex flex-wrap items-center gap-x-6 gap-y-2 p-4 transition hover:bg-surface sm:p-5">
                  <div className="min-w-0 flex-1">
                    <p className="font-semibold text-ink">{o.orderNumber}</p>
                    <p className="text-xs text-subtle">
                      {formatDate(o.createdAt)} · {o.itemCount} item{o.itemCount === 1 ? "" : "s"}
                    </p>
                  </div>
                  <OrderStatusBadge status={o.status} />
                  <p className="w-28 text-right font-heading font-bold text-ink tabular-nums">{formatPrice(o.totalAmount)}</p>
                  <ChevronRight className="size-4 text-subtle" aria-hidden />
                </Link>
              </li>
            ))}
          </ul>
          <Pagination page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
