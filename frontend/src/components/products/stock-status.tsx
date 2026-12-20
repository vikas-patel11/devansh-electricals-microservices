"use client";

import { useQueries, useQuery } from "@tanstack/react-query";
import { CheckCircle2, CircleHelp, Loader2, XCircle } from "lucide-react";
import { ApiClientError } from "@/lib/api/client";
import { inventoryApi } from "@/lib/api/endpoints";
import type { CartItem, Inventory } from "@/types/api";

/** 404 from Inventory Service = this variant has no stock record, i.e. nothing to sell. */
const notTracked = (e: unknown) => e instanceof ApiClientError && e.status === 404;

export function useVariantStock(variantId: number | undefined) {
  return useQuery({
    queryKey: ["stock", variantId],
    queryFn: () => inventoryApi.forVariant(variantId as number),
    enabled: Boolean(variantId),
    staleTime: 20_000,
    retry: false,
  });
}

/** Units that can be sold right now: 0 when out of stock, inactive or not stocked; null while unknown (loading / check failed). */
export function sellableQuantity(q: { data?: Inventory; error: unknown; isLoading: boolean }): number | null {
  if (q.data) return q.data.active ? Math.max(0, q.data.availableQuantity) : 0;
  if (notTracked(q.error)) return 0;
  return null;
}

/** Live availability from Inventory Service — "available" already excludes stock reserved for other customers' orders. */
export function StockStatus({ stock, isLoading, isError, error }: { stock?: Inventory; isLoading: boolean; isError: boolean; error?: unknown }) {
  if (isLoading) {
    return (
      <p className="flex items-center gap-2 text-sm text-subtle">
        <Loader2 className="size-4 animate-spin" aria-hidden /> Checking availability…
      </p>
    );
  }
  if (notTracked(error) || (stock && (!stock.active || stock.availableQuantity <= 0))) {
    return (
      <p className="flex items-center gap-2 text-sm font-semibold text-error">
        <XCircle className="size-4" aria-hidden /> Out of stock
      </p>
    );
  }
  if (isError || !stock) {
    return (
      <p className="flex items-center gap-2 text-sm text-subtle">
        <CircleHelp className="size-4" aria-hidden /> Couldn&apos;t check availability right now — please try again shortly
      </p>
    );
  }
  return (
    <p className="flex items-center gap-2 text-sm font-semibold text-success">
      <CheckCircle2 className="size-4" aria-hidden />
      {stock.lowStock ? `Only ${stock.availableQuantity} left in stock` : "In stock"}
    </p>
  );
}

export interface CartStockProblem {
  variantId: number;
  name: string;
  /** 0 = out of stock. */
  available: number;
  wanted: number;
}

/**
 * Live stock for every cart line. `problems` lists lines that can't be
 * fulfilled as they stand; `ready` is false until every line has been checked.
 */
export function useCartStock(items: CartItem[]) {
  const queries = useQueries({
    queries: items.map((i) => ({
      queryKey: ["stock", i.variantId],
      queryFn: () => inventoryApi.forVariant(i.variantId),
      staleTime: 15_000,
      retry: false,
    })),
  });
  const byVariant = new Map<number, number | null>();
  const problems: CartStockProblem[] = [];
  let unknown = false;
  items.forEach((item, idx) => {
    const q = queries[idx];
    const available = q ? sellableQuantity(q) : null;
    byVariant.set(item.variantId, available);
    if (available === null) {
      if (!q?.isLoading) unknown = true;
      return;
    }
    if (available < item.quantity) {
      problems.push({ variantId: item.variantId, name: item.productName ?? item.sku ?? `Item #${item.variantId}`, available, wanted: item.quantity });
    }
  });
  const loading = queries.some((q) => q.isLoading);
  return { byVariant, problems, loading, unknown, ready: !loading && !unknown };
}
