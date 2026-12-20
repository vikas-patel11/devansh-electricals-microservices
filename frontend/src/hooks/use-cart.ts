"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { usePathname, useRouter } from "next/navigation";
import { toast } from "sonner";
import { cartApi } from "@/lib/api/endpoints";
import { ApiClientError } from "@/lib/api/client";
import { useSession } from "./use-session";
import type { Cart } from "@/types/api";

export const cartKey = ["cart"] as const;

/** Cart Service is the source of truth — this is only a cached read of it, never an authoritative local cart. */
export function useCart() {
  const { isAuthenticated } = useSession();
  return useQuery({ queryKey: cartKey, queryFn: cartApi.get, enabled: isAuthenticated, staleTime: 15_000 });
}

export function useCartCount(): number {
  const { data } = useCart();
  return data?.itemCount ?? 0;
}

function useCartMutation<TArgs>(fn: (args: TArgs) => Promise<Cart | void>, successMessage?: string) {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: fn,
    onSuccess: (cart) => {
      if (cart) queryClient.setQueryData(cartKey, cart);
      else queryClient.invalidateQueries({ queryKey: cartKey });
      if (successMessage) toast.success(successMessage);
    },
    onError: (error) => toast.error(error instanceof ApiClientError ? error.message : "Couldn't update your cart."),
  });
}

export function useAddToCart() {
  const { isAuthenticated } = useSession();
  const router = useRouter();
  const pathname = usePathname();
  const mutation = useCartMutation(
    ({ variantId, quantity }: { variantId: number; quantity: number }) => cartApi.add(variantId, quantity),
    "Added to your cart",
  );
  return {
    ...mutation,
    add: (variantId: number, quantity: number) => {
      if (!isAuthenticated) {
        // Carts belong to an account on the backend; send the visitor to sign in and come back.
        router.push(`/login?next=${encodeURIComponent(pathname)}`);
        return;
      }
      mutation.mutate({ variantId, quantity });
    },
  };
}

export function useUpdateCartItem() {
  return useCartMutation(({ variantId, quantity }: { variantId: number; quantity: number }) => cartApi.update(variantId, quantity));
}

export function useRemoveCartItem() {
  return useCartMutation((variantId: number) => cartApi.remove(variantId), "Removed from cart");
}

export function useClearCart() {
  return useCartMutation(() => cartApi.clear(), "Cart cleared");
}
