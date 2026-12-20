"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { Field } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { inventoryApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";

export type StockMode = "in" | "adjust";

/** Goods received (stock-in, positive) or a manual correction (adjust, ±). Both are recorded in Inventory Service's movement history. */
export function StockDialog({
  variantId,
  sku,
  mode,
  open,
  onOpenChange,
}: {
  variantId: number;
  sku?: string;
  mode: StockMode;
  open: boolean;
  onOpenChange: (open: boolean) => void;
}) {
  const qc = useQueryClient();
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  const [error, setError] = useState<string | null>(null);

  const save = useMutation({
    mutationFn: () => {
      const n = Number(amount);
      return mode === "in"
        ? inventoryApi.stockIn({ variantId, quantity: n, note: note || undefined })
        : inventoryApi.adjust({ variantId, delta: n, note: note || undefined });
    },
    onSuccess: (inv) => {
      qc.setQueryData(["stock", variantId], inv);
      qc.invalidateQueries({ queryKey: ["admin", "low-stock"] });
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      toast.success(`Stock updated — ${inv.availableQuantity} available`);
      setAmount("");
      setNote("");
      onOpenChange(false);
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const submit = () => {
    const n = Number(amount);
    if (!Number.isInteger(n) || n === 0 || (mode === "in" && n < 1)) {
      setError(mode === "in" ? "Enter a whole number of 1 or more" : "Enter a non-zero whole number, e.g. 5 or -2");
      return;
    }
    setError(null);
    save.mutate();
  };

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{mode === "in" ? "Receive stock" : "Adjust stock"}</DialogTitle>
          <DialogDescription>
            {sku ? <span className="font-mono">{sku}</span> : `Variant #${variantId}`} —{" "}
            {mode === "in" ? "add goods received to available stock." : "correct stock for damage, loss or a stock-take (use a negative number to reduce)."}
          </DialogDescription>
        </DialogHeader>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            submit();
          }}
        >
          <Field id="stock-amount" label={mode === "in" ? "Quantity received" : "Change (±)"} error={error ?? undefined}>
            <Input id="stock-amount" type="number" step={1} value={amount} onChange={(e) => setAmount(e.target.value)} aria-invalid={!!error} autoFocus />
          </Field>
          <Field id="stock-note" label="Note" hint={mode === "in" ? "e.g. supplier invoice number" : "Reason for the correction"}>
            <Input id="stock-note" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} />
          </Field>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={() => onOpenChange(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={save.isPending}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}
