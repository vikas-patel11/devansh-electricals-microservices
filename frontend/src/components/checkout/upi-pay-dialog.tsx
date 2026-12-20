"use client";

import { useQuery } from "@tanstack/react-query";
import { Loader2, QrCode, Smartphone } from "lucide-react";
import QRCode from "qrcode";
import Link from "next/link";
import { useEffect, useState } from "react";
import { useSession } from "@/hooks/use-session";
import { Field } from "@/components/common/form-controls";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { inventoryApi } from "@/lib/api/endpoints";
import { formatPrice } from "@/lib/utils/format";

const UTR_PATTERN = /^[A-Za-z0-9]{6,35}$/;

/**
 * Pay-by-UPI step at checkout: shows a QR code for exactly the order total.
 * The order is only placed after the customer confirms they've paid and
 * enters the UPI transaction ID, which is saved on the order for the shop to
 * match against its UPI/bank statement. (A UPI QR can't confirm payment by
 * itself; automatic confirmation comes with the payment gateway later.)
 *
 * If the shop hasn't set a UPI ID yet, it falls back to placing the order
 * directly, as before.
 */
export function UpiPayDialog({
  open,
  onOpenChange,
  amount,
  pending,
  onConfirm,
}: {
  open: boolean;
  onOpenChange: (open: boolean) => void;
  amount: number;
  pending: boolean;
  onConfirm: (paymentReference?: string) => void;
}) {
  const { isAdmin } = useSession();
  // Refetched each time the window opens, so a UPI ID saved meanwhile shows up straight away.
  const info = useQuery({ queryKey: ["shop-payment-info"], queryFn: inventoryApi.shopPaymentInfo, enabled: open, staleTime: 0 });
  const [qr, setQr] = useState<string | null>(null);
  const [utr, setUtr] = useState("");
  const [paid, setPaid] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const upiId = info.data?.upiId ?? null;
  const payee = info.data?.payeeName ?? "Devansh Electricals";
  const link = upiId
    ? `upi://pay?pa=${encodeURIComponent(upiId)}&pn=${encodeURIComponent(payee)}&am=${amount.toFixed(2)}&cu=INR&tn=${encodeURIComponent("Order payment")}`
    : null;

  useEffect(() => {
    let cancelled = false;
    if (!link) return;
    QRCode.toDataURL(link, { width: 260, margin: 1, errorCorrectionLevel: "M" })
      .then((url) => !cancelled && setQr(url))
      .catch(() => !cancelled && setQr(null));
    return () => {
      cancelled = true;
    };
  }, [link]);

  const submit = () => {
    if (!paid) return setError(`Tick the box once you've paid ${formatPrice(amount)}`);
    if (!UTR_PATTERN.test(utr.trim())) return setError("Enter the UPI transaction ID / UTR from your payment app (letters and numbers)");
    setError(null);
    onConfirm(utr.trim());
  };

  return (
    <Dialog open={open} onOpenChange={(o) => !pending && onOpenChange(o)}>
      <DialogContent className="max-h-[92vh] overflow-y-auto sm:max-w-md">
        <DialogHeader>
          <DialogTitle className="flex items-center gap-2 font-heading text-navy">
            <QrCode className="size-5" aria-hidden /> Pay {formatPrice(amount)}
          </DialogTitle>
          <DialogDescription>Scan with any UPI app (Google Pay, PhonePe, Paytm, BHIM). The amount is filled in for you.</DialogDescription>
        </DialogHeader>

        {info.isLoading ? (
          <Skeleton className="mx-auto size-64 rounded-xl" />
        ) : !upiId ? (
          <div className="space-y-4">
            {isAdmin && (
              <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900 ring-1 ring-amber-200">
                <strong>Shop owner:</strong> no UPI ID is saved, so no QR code can be shown. Add it in{" "}
                <Link href="/admin/shop-settings" className="font-semibold underline">Admin → Shop &amp; GST details → UPI ID</Link>, then reopen this window.
              </p>
            )}
            <p className="rounded-lg bg-surface p-3 text-sm text-subtle">
              Online UPI payment isn&apos;t set up yet. Place your order and we&apos;ll collect payment as shown on the order page.
            </p>
            <Button variant="cta" size="xl" className="w-full" disabled={pending} onClick={() => onConfirm(undefined)}>
              {pending && <Loader2 className="animate-spin" aria-hidden />} Place order
            </Button>
          </div>
        ) : (
          <form className="space-y-4" onSubmit={(e) => { e.preventDefault(); submit(); }}>
            <div className="flex flex-col items-center gap-2 rounded-xl border border-line bg-white p-4">
              {qr ? (
                // eslint-disable-next-line @next/next/no-img-element -- data: URL generated in the browser
                <img src={qr} alt={`UPI QR code to pay ${formatPrice(amount)} to ${payee}`} width={260} height={260} className="size-64" />
              ) : (
                <Skeleton className="size-64" />
              )}
              <p className="text-center text-sm">
                <span className="block font-heading text-2xl font-extrabold text-navy tabular-nums">{formatPrice(amount)}</span>
                <span className="text-subtle">to {payee} · <span className="font-mono">{upiId}</span></span>
              </p>
              {link && (
                <a href={link} className="inline-flex items-center gap-1.5 text-sm font-semibold text-navy hover:underline sm:hidden">
                  <Smartphone className="size-4" aria-hidden /> Open UPI app
                </a>
              )}
            </div>

            <label className="flex cursor-pointer items-start gap-2.5 text-sm">
              <input type="checkbox" className="mt-0.5 size-4 accent-[#102f59]" checked={paid} onChange={(e) => setPaid(e.target.checked)} />
              <span>I have paid <strong>{formatPrice(amount)}</strong></span>
            </label>
            <Field id="utr" label="UPI transaction ID / UTR" hint="Shown in your UPI app after paying, usually 12 digits">
              <Input id="utr" value={utr} maxLength={35} onChange={(e) => setUtr(e.target.value.replace(/\s/g, ""))} className="h-10 font-mono" autoComplete="off" />
            </Field>
            {error && <p role="alert" className="rounded-lg bg-red-50 px-3 py-2 text-sm font-medium text-error">{error}</p>}
            <Button type="submit" variant="cta" size="xl" className="w-full" disabled={pending}>
              {pending && <Loader2 className="animate-spin" aria-hidden />} {pending ? "Placing order…" : "Confirm payment & place order"}
            </Button>
            <p className="text-center text-xs text-subtle">Don&apos;t close this window until your order is placed.</p>
          </form>
        )}
      </DialogContent>
    </Dialog>
  );
}
