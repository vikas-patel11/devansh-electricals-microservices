"use client";

import { Loader2, ShoppingCart } from "lucide-react";
import { usePathname, useRouter, useSearchParams } from "next/navigation";
import { useMemo, useState } from "react";
import { QuantitySelector } from "@/components/common/form-controls";
import { Price } from "@/components/common/price";
import { Button } from "@/components/ui/button";
import { useAddToCart } from "@/hooks/use-cart";
import { cn } from "@/lib/utils";
import type { ProductVariant } from "@/types/api";
import { useQuery } from "@tanstack/react-query";
import { catalogApi } from "@/lib/api/endpoints";
import { BrandLogo } from "./brand-logo";
import { sellableQuantity, StockStatus, useVariantStock } from "./stock-status";
import { VariantChooser } from "./variant-chooser";

function variantLabel(v: ProductVariant): string {
  return [v.size, v.color].filter(Boolean).join(" · ") || v.sku;
}

/** Technical specifications for the selected variant — only fields the backend actually has values for. */
function SpecTable({ v }: { v: ProductVariant }) {
  const rows: [string, string | null][] = [
    ["Brand", v.brandName],
    ["SKU", v.sku],
    ["Size", v.size],
    ["Colour", v.color],
    ["Unit", v.unit],
    ["Weight", v.weight !== null && v.weight !== undefined ? `${v.weight} kg` : null],
    ["GST", v.gstPercentage !== null && v.gstPercentage !== undefined ? `${v.gstPercentage}%` : null],
  ];
  return (
    <div>
      <h2 className="text-sm font-bold text-navy">Specifications</h2>
      <dl className="mt-3 divide-y divide-line overflow-hidden rounded-lg border border-line text-sm">
        {rows
          .filter(([, value]) => value)
          .map(([label, value]) => (
            <div key={label} className="grid grid-cols-[8rem_1fr] bg-white">
              <dt className="bg-surface px-3 py-2.5 font-medium text-subtle">{label}</dt>
              <dd className="px-3 py-2.5 text-ink">{value}</dd>
            </div>
          ))}
      </dl>
      {v.specifications && <p className="mt-3 text-sm leading-relaxed whitespace-pre-line text-ink">{v.specifications}</p>}
    </div>
  );
}

export function PurchasePanel({ variants }: { variants: ProductVariant[] }) {
  const router = useRouter();
  const pathname = usePathname();
  const params = useSearchParams();
  const sellable = useMemo(() => variants.filter((v) => v.status === "ACTIVE"), [variants]);

  const requested = Number(params.get("variant"));
  const [selectedId, setSelectedId] = useState<number | undefined>(
    (sellable.find((v) => v.id === requested) ?? sellable[0])?.id,
  );
  const [quantity, setQuantity] = useState(1);
  const selected = sellable.find((v) => v.id === selectedId);
  const stock = useVariantStock(selected?.id);
  const addToCart = useAddToCart();
  const brandsQuery = useQuery({ queryKey: ["brands"], queryFn: catalogApi.brands, staleTime: 10 * 60_000 });
  const brandLogo = brandsQuery.data?.find((b) => b.id === selected?.brandId)?.logoUrl ?? null;
  const hasAttributes = useMemo(
    () => (["brandName", "size", "color"] as const).some((d) => new Set(sellable.map((v) => v[d]).filter(Boolean)).size > 1),
    [sellable],
  );

  if (!selected) {
    return <p className="rounded-lg bg-surface p-4 text-sm text-subtle">This product has no options available to buy right now.</p>;
  }

  // Only sell what Inventory confirms is on the shelf: a variant with no stock record counts as out of stock,
  // and while stock can't be checked the button stays disabled rather than letting an order fail later.
  const onShelf = sellableQuantity(stock);
  const outOfStock = onShelf === 0;
  const stockUnknown = onShelf === null;
  const maxQty = onShelf && onShelf > 0 ? Math.min(999, onShelf) : 1;

  const choose = (id: number) => {
    setSelectedId(id);
    setQuantity(1);
    const next = new URLSearchParams(params);
    next.set("variant", String(id));
    router.replace(`${pathname}?${next.toString()}`, { scroll: false });
  };

  return (
    <div className="space-y-6">
      <div>
        <div className="flex flex-wrap items-center gap-x-3 gap-y-2 text-sm text-subtle">
          <span className="flex items-center gap-2">
            by
            {brandLogo ? (
              <span className="flex h-8 items-center rounded-md border border-line bg-white px-2">
                <BrandLogo name={selected.brandName} logoUrl={brandLogo} className="h-5 w-20" sizes="80px" />
              </span>
            ) : (
              <span className="font-semibold text-navy">{selected.brandName}</span>
            )}
          </span>
          <span className="text-line">|</span>
          <span>SKU <span className="font-mono text-xs text-ink">{selected.sku}</span></span>
        </div>
        <Price price={selected.price} discountPrice={selected.discountPrice} size="lg" className="mt-3" />
        <p className="mt-1 text-xs text-subtle">
          {selected.gstPercentage ? `+ ${selected.gstPercentage}% GST, calculated at checkout` : "GST calculated at checkout"}
          {selected.unit ? ` · per ${selected.unit}` : ""}
        </p>
      </div>

      {sellable.length > 1 && hasAttributes && <VariantChooser variants={sellable} selected={selected} onChoose={choose} />}

      {sellable.length > 1 && !hasAttributes && (
        <fieldset>
          <legend className="text-sm font-bold text-navy">Choose an option</legend>
          <div className="mt-3 grid grid-cols-1 gap-2 sm:grid-cols-2">
            {sellable.map((v) => (
              <label
                key={v.id}
                className={cn(
                  "flex cursor-pointer items-center justify-between gap-3 rounded-lg border p-3 text-sm transition has-focus-visible:ring-3 has-focus-visible:ring-navy/20",
                  v.id === selected.id ? "border-navy bg-navy/[0.04] ring-1 ring-navy" : "border-line hover:border-navy/40",
                )}
              >
                <input type="radio" name="variant" value={v.id} checked={v.id === selected.id} onChange={() => choose(v.id)} className="sr-only" />
                <span className="min-w-0">
                  <span className="block truncate font-semibold text-ink">{variantLabel(v)}</span>
                  <span className="block truncate text-xs text-subtle">{v.brandName}</span>
                </span>
                <span className="shrink-0 font-semibold text-navy tabular-nums">
                  ₹{(v.effectivePrice ?? v.price).toLocaleString("en-IN")}
                </span>
              </label>
            ))}
          </div>
        </fieldset>
      )}

      <StockStatus stock={stock.data} isLoading={stock.isLoading} isError={stock.isError} error={stock.error} />

      <div className="flex flex-wrap items-center gap-3">
        <QuantitySelector value={Math.min(quantity, maxQty)} onChange={setQuantity} max={maxQty} disabled={outOfStock || stockUnknown} />
        <Button
          variant="cta"
          size="xl"
          className="min-w-48 flex-1 sm:flex-none"
          disabled={outOfStock || stockUnknown || addToCart.isPending}
          onClick={() => addToCart.add(selected.id, Math.min(quantity, maxQty))}
        >
          {addToCart.isPending ? <Loader2 className="animate-spin" aria-hidden /> : <ShoppingCart aria-hidden />}
          {outOfStock ? "Out of stock" : addToCart.isPending ? "Adding…" : "Add to cart"}
        </Button>
      </div>

      <SpecTable v={selected} />
    </div>
  );
}
