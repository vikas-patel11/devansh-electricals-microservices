"use client";

import { useQuery } from "@tanstack/react-query";
import { shopApi } from "@/lib/api/endpoints";

/** The shop's invoice details, cached for the session (used when printing invoices and credit notes). */
export function useShopSettings() {
  return useQuery({ queryKey: ["admin", "shop", "settings"], queryFn: shopApi.settings, staleTime: 5 * 60_000 });
}
