"use client";

import { useQuery } from "@tanstack/react-query";
import { Flame, Trophy } from "lucide-react";
import { inventoryApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";

/** Best-seller ranks from real online + shop sales (last 90 days), shared by every badge on the page. */
export function useBestSellers() {
  return useQuery({
    queryKey: ["best-sellers"],
    queryFn: inventoryApi.bestSellers,
    staleTime: 10 * 60_000,
    retry: false,
  });
}

/**
 * "#1 in Fans" for the top seller of its category; "Bestseller" for the
 * overall top 10 or a category's top 3. Renders nothing otherwise (or while
 * loading), so it never invents a claim.
 */
export function BestsellerBadge({ productId, className, size = "sm" }: { productId: number; className?: string; size?: "sm" | "md" }) {
  const { data } = useBestSellers();
  const rank = data?.find((b) => b.productId === productId);
  if (!rank) return null;
  const top = rank.categoryRank === 1 && rank.categoryName;
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 rounded-md font-bold shadow-sm",
        top ? "bg-orange text-white" : "bg-navy text-white",
        size === "sm" ? "px-1.5 py-0.5 text-[10px]" : "px-2.5 py-1 text-xs",
        className,
      )}
      title={top ? `Best-selling product in ${rank.categoryName}` : "One of our best-selling products"}
    >
      {top ? <Trophy className={size === "sm" ? "size-3" : "size-3.5"} aria-hidden /> : <Flame className={size === "sm" ? "size-3" : "size-3.5"} aria-hidden />}
      {top ? `#1 in ${rank.categoryName}` : "Bestseller"}
    </span>
  );
}
