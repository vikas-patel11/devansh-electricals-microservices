import Image from "next/image";
import Link from "next/link";
import { ArrowRight } from "lucide-react";
import type { Category, CategoryBrands } from "@/types/api";
import { BrandLogo } from "./brand-logo";
import { CategoryIcon } from "./category-icon";

const MAX_BRANDS = 4;

/** Big visual category card: image, product count and the brands this category is stocked in. */
export function CategoryTile({ category, info }: { category: Category; info?: CategoryBrands }) {
  const brands = info?.brands ?? [];
  return (
    <Link
      href={`/products?categoryId=${category.id}`}
      className="group relative flex h-full flex-col overflow-hidden rounded-2xl border border-line bg-white transition duration-200 hover:-translate-y-0.5 hover:border-navy/25 hover:shadow-[0_14px_32px_-16px_rgba(16,47,89,0.35)]"
    >
      <div className="relative aspect-[4/3] overflow-hidden bg-gradient-to-br from-surface via-white to-orange/[0.06]">
        {category.imageUrl ? (
          <Image src={category.imageUrl} alt="" fill sizes="(min-width: 1024px) 25vw, (min-width: 768px) 33vw, 50vw"
            className="object-contain p-5 transition duration-300 group-hover:scale-105" />
        ) : (
          <div className="flex size-full items-center justify-center text-navy/70 transition group-hover:text-orange-dark">
            <CategoryIcon name={category.name} className="size-16" strokeWidth={1.3} />
          </div>
        )}
        {info && info.productCount > 0 && (
          <span className="absolute top-3 left-3 rounded-full bg-white/90 px-2.5 py-0.5 text-[11px] font-semibold text-navy shadow-sm backdrop-blur">
            {info.productCount} product{info.productCount === 1 ? "" : "s"}
          </span>
        )}
      </div>

      <div className="flex flex-1 flex-col border-t border-line/70 p-4">
        <h3 className="flex items-center justify-between gap-2 text-base font-bold text-ink group-hover:text-navy">
          {category.name}
          <ArrowRight className="size-4 shrink-0 text-subtle transition group-hover:translate-x-0.5 group-hover:text-orange" aria-hidden />
        </h3>
        {category.description && <p className="mt-1 line-clamp-2 text-sm text-subtle">{category.description}</p>}
        {brands.length > 0 && (
          <div className="mt-auto pt-3">
            <ul className="flex flex-wrap items-center gap-1.5" aria-label={`Brands: ${brands.map((b) => b.name).join(", ")}`}>
              {brands.slice(0, MAX_BRANDS).map((b) => (
                <li key={b.id} className="flex h-8 w-16 items-center justify-center rounded-md border border-line bg-white px-1.5" title={b.name}>
                  <BrandLogo name={b.name} logoUrl={b.logoUrl} className="h-5 w-full text-[10px]" sizes="64px" />
                </li>
              ))}
              {brands.length > MAX_BRANDS && <li className="text-xs font-medium text-subtle">+{brands.length - MAX_BRANDS}</li>}
            </ul>
          </div>
        )}
      </div>
    </Link>
  );
}
