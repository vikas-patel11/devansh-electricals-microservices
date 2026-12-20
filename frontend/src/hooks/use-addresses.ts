"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { toast } from "sonner";
import { addressApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import type { AddressInput } from "@/types/api";

export const addressesKey = ["addresses"] as const;

export function useAddresses() {
  return useQuery({ queryKey: addressesKey, queryFn: addressApi.list });
}

export function useAddressMutations() {
  const qc = useQueryClient();
  const refresh = () => qc.invalidateQueries({ queryKey: addressesKey });
  return {
    create: useMutation({ mutationFn: (input: AddressInput) => addressApi.create(input), onSuccess: () => { refresh(); toast.success("Address saved"); } }),
    update: useMutation({
      mutationFn: ({ id, input }: { id: number; input: AddressInput }) => addressApi.update(id, input),
      onSuccess: () => { refresh(); toast.success("Address updated"); },
    }),
    remove: useMutation({ mutationFn: (id: number) => addressApi.remove(id), onSuccess: () => { refresh(); toast.success("Address deleted"); }, onError: (e) => applyServerErrors(e) }),
    setDefault: useMutation({ mutationFn: (id: number) => addressApi.setDefault(id), onSuccess: () => { refresh(); toast.success("Default address updated"); }, onError: (e) => applyServerErrors(e) }),
  };
}
