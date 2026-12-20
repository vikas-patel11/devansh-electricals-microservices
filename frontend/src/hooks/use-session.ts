"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useRouter } from "next/navigation";
import { authApi } from "@/lib/api/endpoints";

export const sessionKey = ["session"] as const;

export function useSession() {
  const query = useQuery({ queryKey: sessionKey, queryFn: authApi.session, staleTime: 60_000 });
  const user = query.data ?? null;
  return {
    user,
    isLoading: query.isLoading,
    isAuthenticated: Boolean(user),
    isStaff: user?.role === "ADMIN" || user?.role === "SELLER",
    isAdmin: user?.role === "ADMIN",
  };
}

export function useLogout() {
  const queryClient = useQueryClient();
  const router = useRouter();
  return useMutation({
    mutationFn: authApi.logout,
    onSettled: () => {
      // Drop every cached private response (cart, orders, profile…) for this browser.
      queryClient.clear();
      router.push("/");
      router.refresh();
    },
  });
}
