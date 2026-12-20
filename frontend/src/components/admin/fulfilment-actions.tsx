"use client";

import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Loader2, RefreshCw, Send, Truck, Undo2 } from "lucide-react";
import { useState } from "react";
import { toast } from "sonner";
import { Field, NativeSelect } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { adminApi } from "@/lib/api/endpoints";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice } from "@/lib/utils/format";
import { SHIPMENT_STATUS } from "@/lib/utils/status";
import type { Payment, Shipment, ShipmentStatus } from "@/types/api";

/** Next statuses an admin can record, mirroring Shipping Service's transition table (DISPATCHED has its own action). */
const NEXT: Partial<Record<ShipmentStatus, ShipmentStatus[]>> = {
  DISPATCHED: ["IN_TRANSIT", "OUT_FOR_DELIVERY", "DELIVERED", "DELIVERY_FAILED"],
  IN_TRANSIT: ["OUT_FOR_DELIVERY", "DELIVERED", "DELIVERY_FAILED"],
  OUT_FOR_DELIVERY: ["DELIVERED", "DELIVERY_FAILED"],
  DELIVERY_FAILED: ["OUT_FOR_DELIVERY", "DELIVERED"],
};

export function ShipmentActions({ shipment, onChanged }: { shipment: Shipment; onChanged: (s: Shipment) => void }) {
  const [dispatchOpen, setDispatchOpen] = useState(false);
  const [statusOpen, setStatusOpen] = useState(false);
  const [courier, setCourier] = useState("");
  const [tracking, setTracking] = useState("");
  const [location, setLocation] = useState("");
  const [next, setNext] = useState<ShipmentStatus | "">("");
  const [note, setNote] = useState("");

  const dispatch = useMutation({
    mutationFn: () => adminApi.dispatch(shipment.id, { courierName: courier || undefined, trackingNumber: tracking || undefined, location: location || undefined }),
    onSuccess: (s) => {
      toast.success(`Dispatched — tracking ${s.trackingNumber}`);
      setDispatchOpen(false);
      onChanged(s);
    },
    onError: (e) => applyServerErrors(e),
  });
  const update = useMutation({
    mutationFn: () => adminApi.updateShipment(shipment.id, { status: next as ShipmentStatus, location: location || undefined, note: note || undefined }),
    onSuccess: (s) => {
      toast.success(`Shipment marked ${SHIPMENT_STATUS[s.status].label.toLowerCase()}`);
      setStatusOpen(false);
      setNext("");
      setNote("");
      onChanged(s);
    },
    onError: (e) => applyServerErrors(e),
  });

  const options = NEXT[shipment.status] ?? [];

  return (
    <div className="flex flex-wrap gap-2">
      {shipment.status === "CREATED" && (
        <Button size="sm" onClick={() => setDispatchOpen(true)}>
          <Truck aria-hidden /> Dispatch
        </Button>
      )}
      {options.length > 0 && (
        <Button size="sm" variant="outline" onClick={() => setStatusOpen(true)}>
          <Send aria-hidden /> Update tracking
        </Button>
      )}

      <Dialog open={dispatchOpen} onOpenChange={setDispatchOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="font-heading text-navy">Dispatch {shipment.shipmentNumber}</DialogTitle>
            <DialogDescription>After dispatch the customer can no longer cancel this order themselves.</DialogDescription>
          </DialogHeader>
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); dispatch.mutate(); }}>
            <Field id="d-courier" label="Courier" hint="Leave empty to use the in-house delivery name">
              <Input id="d-courier" value={courier} maxLength={80} onChange={(e) => setCourier(e.target.value)} />
            </Field>
            <Field id="d-tracking" label="Tracking / AWB number" hint="Leave empty to generate one">
              <Input id="d-tracking" value={tracking} maxLength={60} onChange={(e) => setTracking(e.target.value)} className="font-mono" />
            </Field>
            <Field id="d-location" label="Dispatched from">
              <Input id="d-location" value={location} maxLength={120} onChange={(e) => setLocation(e.target.value)} />
            </Field>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setDispatchOpen(false)}>Cancel</Button>
              <Button type="submit" disabled={dispatch.isPending}>
                {dispatch.isPending && <Loader2 className="animate-spin" aria-hidden />} Dispatch
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog open={statusOpen} onOpenChange={setStatusOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="font-heading text-navy">Tracking update</DialogTitle>
            <DialogDescription>Marking a shipment delivered completes the order.</DialogDescription>
          </DialogHeader>
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); if (next) update.mutate(); }}>
            <Field id="s-status" label="New status">
              <NativeSelect id="s-status" value={next} onChange={(e) => setNext(e.target.value as ShipmentStatus)} required>
                <option value="">Select</option>
                {options.map((o) => (
                  <option key={o} value={o}>{SHIPMENT_STATUS[o].label}</option>
                ))}
              </NativeSelect>
            </Field>
            <Field id="s-location" label="Location">
              <Input id="s-location" value={location} maxLength={120} onChange={(e) => setLocation(e.target.value)} />
            </Field>
            <Field id="s-note" label="Note" hint={next === "DELIVERY_FAILED" ? "Shown to the customer as the reason" : undefined}>
              <Input id="s-note" value={note} maxLength={255} onChange={(e) => setNote(e.target.value)} />
            </Field>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setStatusOpen(false)}>Cancel</Button>
              <Button type="submit" disabled={!next || update.isPending}>
                {update.isPending && <Loader2 className="animate-spin" aria-hidden />} Save update
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}

export function PaymentActions({ payment, onChanged }: { payment: Payment; onChanged: (p: Payment) => void }) {
  const qc = useQueryClient();
  const [refundOpen, setRefundOpen] = useState(false);
  const [amount, setAmount] = useState("");
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);

  const reconcile = useMutation({
    mutationFn: () => adminApi.reconcile(payment.id),
    onSuccess: (p) => {
      toast.success(`Provider reports: ${p.status}`);
      onChanged(p);
      qc.invalidateQueries({ queryKey: ["admin-order"] });
    },
    onError: (e) => applyServerErrors(e),
  });
  const refund = useMutation({
    mutationFn: () => adminApi.refund(payment.id, amount ? Number(amount) : undefined, reason),
    onSuccess: (p) => {
      toast.success(p.status === "REFUNDED" ? "Refund completed" : "Refund submitted to the provider");
      setRefundOpen(false);
      onChanged(p);
    },
    onError: (e) => setError(applyServerErrors(e)),
  });

  const canReconcile = payment.status === "UNKNOWN" || payment.status === "PENDING" || payment.status === "INITIATED";
  return (
    <div className="flex flex-wrap gap-2">
      {canReconcile && (
        <Button size="sm" variant="outline" disabled={reconcile.isPending} onClick={() => reconcile.mutate()}>
          {reconcile.isPending ? <Loader2 className="animate-spin" aria-hidden /> : <RefreshCw aria-hidden />} Check with provider
        </Button>
      )}
      {payment.status === "SUCCESS" && (
        <Button size="sm" variant="outline" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setRefundOpen(true)}>
          <Undo2 aria-hidden /> Refund
        </Button>
      )}

      <Dialog open={refundOpen} onOpenChange={setRefundOpen}>
        <DialogContent className="sm:max-w-md">
          <DialogHeader>
            <DialogTitle className="font-heading text-navy">Refund payment</DialogTitle>
            <DialogDescription>Paid: {formatPrice(payment.amount)}. Leave the amount empty for a full refund.</DialogDescription>
          </DialogHeader>
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              const n = amount ? Number(amount) : payment.amount;
              if (!(n > 0) || n > payment.amount) {
                setError(`Enter an amount between ₹0.01 and ${formatPrice(payment.amount)}`);
                return;
              }
              if (!reason.trim()) {
                setError("Give a reason for the refund");
                return;
              }
              setError(null);
              refund.mutate();
            }}
          >
            <Field id="r-amount" label="Amount (₹)">
              <Input id="r-amount" type="number" step="0.01" min="0.01" max={payment.amount} value={amount} onChange={(e) => setAmount(e.target.value)} />
            </Field>
            <Field id="r-reason" label="Reason" error={error ?? undefined}>
              <Input id="r-reason" value={reason} maxLength={255} onChange={(e) => setReason(e.target.value)} />
            </Field>
            <div className="flex justify-end gap-2">
              <Button type="button" variant="outline" onClick={() => setRefundOpen(false)}>Cancel</Button>
              <Button type="submit" variant="destructive" disabled={refund.isPending}>
                {refund.isPending && <Loader2 className="animate-spin" aria-hidden />} Refund
              </Button>
            </div>
          </form>
        </DialogContent>
      </Dialog>
    </div>
  );
}
