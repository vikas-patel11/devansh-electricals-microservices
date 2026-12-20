import Link from "next/link";
import { ProductImage } from "@/components/common/product-image";
import { Skeleton } from "@/components/ui/skeleton";
import { isLightSwatch, swatchFor } from "@/lib/utils/colors";
import { formatPrice, productHref } from "@/lib/utils/format";
import { cn } from "@/lib/utils";
import type { ProductSummary } from "@/types/api";
import { BestsellerBadge } from "./bestseller-badge";
import { BrandLogo } from "./brand-logo";

const MAX_SIZES = 4;
const MAX_COLORS = 6;

/**
 * Product card built from the catalog summary: brand, real price/MRP/discount,
 * the sizes and colours on offer, and a best-seller tag earned from actual sales.
 */
export function ProductCard({ product, priority = false }: { product: ProductSummary; priority?: boolean }) {
  const brands = product.brands ?? [];
  const sizes = product.sizes ?? [];
  const colors = product.colors ?? [];
  const mrp = product.lowestPriceMrp;
  const discounted = product.lowestPrice !== null && mrp != null && mrp > product.lowestPrice;
  const offPct = product.maxDiscountPercent ?? 0;

  return (
    <Link
      href={productHref(product.id, product.name)}
      className="group relative flex h-full flex-col overflow-hidden rounded-2xl border border-line bg-white transition duration-200 hover:-translate-y-0.5 hover:border-navy/25 hover:shadow-[0_14px_32px_-16px_rgba(16,47,89,0.35)] focus-visible:ring-3 focus-visible:ring-navy/20"
    >
      <div className="relative">
        <ProductImage src={product.imageUrls?.[0]} alt={product.name} priority={priority} className="rounded-none bg-gradient-to-b from-surface to-white [&_img]:p-5 [&_img]:transition [&_img]:duration-300 group-hover:[&_img]:scale-105" />
        <div className="pointer-events-none absolute top-2.5 left-2.5 flex flex-col items-start gap-1.5">
          <BestsellerBadge productId={product.id} />
          {offPct > 0 && <span className="rounded-md bg-green-600 px-1.5 py-0.5 text-[10px] font-bold text-white shadow-sm">{offPct}% OFF</span>}
        </div>
      </div>

      <div className="flex flex-1 flex-col border-t border-line/70 px-3.5 pt-3 pb-3.5">
        <div className="flex h-6 items-center gap-2">
          {brands[0] ? (
            <BrandLogo name={brands[0].name} logoUrl={brands[0].logoUrl} className="h-6 w-20 text-xs" sizes="80px" align="left" />
          ) : (
            <span className="text-[11px] font-semibold tracking-wider text-subtle uppercase">{product.categoryName}</span>
          )}
          {brands.length > 1 && <span className="text-[11px] font-medium text-subtle">+{brands.length - 1} brand{brands.length > 2 ? "s" : ""}</span>}
        </div>

        <h3 className="mt-1.5 line-clamp-2 min-h-[2.5rem] text-sm leading-5 font-semibold text-ink group-hover:text-navy">{product.name}</h3>

        {sizes.length > 0 && (
          <ul className="mt-2 flex flex-wrap gap-1" aria-label="Sizes available">
            {sizes.slice(0, MAX_SIZES).map((s) => (
              <li key={s} className="rounded border border-line bg-surface/70 px-1.5 py-0.5 text-[10px] font-medium text-ink">{s}</li>
            ))}
            {sizes.length > MAX_SIZES && <li className="px-1 py-0.5 text-[10px] font-medium text-subtle">+{sizes.length - MAX_SIZES} more</li>}
          </ul>
        )}

        {colors.length > 0 && (
          <ul className="mt-2 flex flex-wrap items-center gap-1" aria-label={`Colours: ${colors.join(", ")}`}>
            {colors.slice(0, MAX_COLORS).map((c) => {
              const hex = swatchFor(c);
              return hex ? (
                <li key={c} title={c} className={cn("size-3.5 rounded-full ring-1", isLightSwatch(hex) ? "ring-slate-300" : "ring-black/10")} style={{ background: hex }} />
              ) : (
                <li key={c} className="rounded border border-line px-1 text-[10px] text-subtle">{c}</li>
              );
            })}
            {colors.length > MAX_COLORS && <li className="text-[10px] font-medium text-subtle">+{colors.length - MAX_COLORS}</li>}
          </ul>
        )}

        <div className="mt-auto flex items-end justify-between gap-2 pt-3">
          {product.lowestPrice !== null ? (
            <p className="leading-tight">
              {product.variantCount > 1 && <span className="block text-[10px] font-medium text-subtle uppercase">Starting at</span>}
              <span className="font-heading text-lg font-extrabold text-ink tabular-nums">{formatPrice(product.lowestPrice)}</span>
              {discounted && <span className="ml-1.5 text-xs text-subtle line-through tabular-nums">{formatPrice(mrp)}</span>}
            </p>
          ) : (
            <p className="text-xs font-medium text-subtle">Price on request</p>
          )}
          {product.variantCount > 1 && (
            <span className="shrink-0 rounded-md bg-navy/[0.06] px-2 py-0.5 text-[11px] font-semibold text-navy">{product.variantCount} options</span>
          )}
        </div>
      </div>
    </Link>
  );
}

export function ProductGrid({ products, priorityCount = 0 }: { products: ProductSummary[]; priorityCount?: number }) {
  return (
    <ul className="grid grid-cols-2 gap-3 sm:gap-4 md:grid-cols-3 xl:grid-cols-4">
      {products.map((p, i) => (
        <li key={p.id}>
          <ProductCard product={p} priority={i < priorityCount} />
        </li>
      ))}
    </ul>
  );
}

export function ProductGridSkeleton({ count = 8 }: { count?: number }) {
  return (
    <ul className="grid grid-cols-2 gap-3 sm:gap-4 md:grid-cols-3 xl:grid-cols-4" aria-busy="true" aria-label="Loading products">
      {Array.from({ length: count }, (_, i) => (
        <li key={i} className="overflow-hidden rounded-2xl border border-line bg-white">
          <Skeleton className="aspect-square w-full rounded-none" />
          <div className="p-3.5">
            <Skeleton className="h-4 w-16" />
            <Skeleton className="mt-2 h-4 w-5/6" />
            <Skeleton className="mt-4 h-6 w-1/2" />
          </div>
        </li>
      ))}
    </ul>
  );
}
