import type { Metadata } from "next";
import Link from "next/link";
import { SearchX, SlidersHorizontal, X } from "lucide-react";
import { Suspense, type ReactNode } from "react";
import { Pagination } from "@/components/common/pagination";
import { EmptyState, ErrorState } from "@/components/common/states";
import { ProductGrid, ProductGridSkeleton } from "@/components/products/product-card";
import { SortSelect } from "@/components/products/sort-select";
import { buttonVariants } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { BrandLogo } from "@/components/products/brand-logo";
import { fetchBrands, fetchCategories, fetchCategoryBrands, searchProducts } from "@/lib/server/catalog";
import { cn } from "@/lib/utils";
import type { Brand, Category, CategoryBrands, ProductSort } from "@/types/api";

export const metadata: Metadata = {
  title: "Shop electrical products",
  description: "Browse wires and cables, switches and sockets, LED lighting, fans, MCBs, fittings and more from trusted brands.",
};

const PAGE_SIZE = 12;

interface Filters {
  query?: string;
  categoryId?: number;
  brandId?: number;
  sort: ProductSort;
  page: number;
}

function parseFilters(sp: Record<string, string | string[] | undefined>): Filters {
  const one = (k: string) => (Array.isArray(sp[k]) ? sp[k][0] : sp[k]);
  const num = (k: string) => {
    const n = Number(one(k));
    return Number.isInteger(n) && n > 0 ? n : undefined;
  };
  const page = Number(one("page"));
  return {
    query: one("query")?.trim() || undefined,
    categoryId: num("categoryId"),
    brandId: num("brandId"),
    sort: one("sort") === "name" ? "name" : "newest",
    page: Number.isInteger(page) && page > 0 ? page : 0,
  };
}

function hrefWith(f: Filters, change: Partial<Filters>): string {
  const next = { ...f, ...change, page: change.page ?? 0 };
  const qs = new URLSearchParams();
  if (next.query) qs.set("query", next.query);
  if (next.categoryId) qs.set("categoryId", String(next.categoryId));
  if (next.brandId) qs.set("brandId", String(next.brandId));
  if (next.sort !== "newest") qs.set("sort", next.sort);
  if (next.page > 0) qs.set("page", String(next.page));
  const s = qs.toString();
  return `/products${s ? `?${s}` : ""}`;
}

function FilterGroup({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <h2 className="text-xs font-bold tracking-wider text-subtle uppercase">{title}</h2>
      <ul className="mt-3 space-y-0.5">{children}</ul>
    </div>
  );
}

function FilterLink({ href, active, children }: { href: string; active: boolean; children: ReactNode }) {
  return (
    <li>
      <Link
        href={href}
        aria-current={active ? "true" : undefined}
        className={cn(
          "flex items-center justify-between rounded-md px-2.5 py-1.5 text-sm transition",
          active ? "bg-navy text-white" : "text-ink hover:bg-surface hover:text-navy",
        )}
      >
        {children}
      </Link>
    </li>
  );
}

/** A brand in the filter, with how many products it has in the current category (or overall). */
type BrandOption = Brand & { count?: number };

function Sidebar({ f, categories, brands, counts }: { f: Filters; categories: Category[]; brands: BrandOption[]; counts: Map<number, number> }) {
  return (
    <div className="space-y-7">
      <FilterGroup title="Category">
        <FilterLink href={hrefWith(f, { categoryId: undefined })} active={!f.categoryId}>
          All categories
        </FilterLink>
        {categories.map((c) => (
          <FilterLink key={c.id} href={hrefWith(f, { categoryId: c.id, brandId: undefined })} active={f.categoryId === c.id}>
            <span>{c.name}</span>
            {counts.get(c.id) ? <span className={cn("text-xs tabular-nums", f.categoryId === c.id ? "text-white/80" : "text-subtle")}>{counts.get(c.id)}</span> : null}
          </FilterLink>
        ))}
      </FilterGroup>
      {brands.length > 0 && (
        <FilterGroup title={f.categoryId ? "Brands in this category" : "Brand"}>
          <FilterLink href={hrefWith(f, { brandId: undefined })} active={!f.brandId}>
            All brands
          </FilterLink>
          {brands.map((b) => (
            <FilterLink key={b.id} href={hrefWith(f, { brandId: b.id })} active={f.brandId === b.id}>
              <span className="flex min-w-0 items-center gap-2">
                <span className="flex h-6 w-12 shrink-0 items-center justify-center rounded bg-white px-1">
                  <BrandLogo name={b.name} logoUrl={b.logoUrl} className="h-4 w-full text-[9px]" sizes="48px" />
                </span>
                <span className="truncate">{b.name}</span>
              </span>
              {b.count ? <span className={cn("text-xs tabular-nums", f.brandId === b.id ? "text-white/80" : "text-subtle")}>{b.count}</span> : null}
            </FilterLink>
          ))}
        </FilterGroup>
      )}
    </div>
  );
}

/**
 * Brands to offer in the filter: only those stocked in the chosen category
 * (with their product counts there), otherwise every brand with its total.
 */
function brandFilter(brands: Brand[], info: CategoryBrands[], categoryId?: number) {
  const categoryCounts = new Map(info.map((c) => [c.categoryId, c.productCount]));
  const counts = new Map<number, number>();
  for (const c of info) {
    if (categoryId && c.categoryId !== categoryId) continue;
    for (const b of c.brands) counts.set(b.id, (counts.get(b.id) ?? 0) + b.productCount);
  }
  const brandOptions: BrandOption[] = brands
    .filter((b) => !categoryId || counts.has(b.id))
    .map((b) => ({ ...b, count: counts.get(b.id) }))
    .sort((a, b) => (b.count ?? 0) - (a.count ?? 0) || a.name.localeCompare(b.name));
  return { brandOptions, categoryCounts };
}

async function Results({ searchParams }: { searchParams: PageProps<"/products">["searchParams"] }) {
  const f = parseFilters(await searchParams);
  const [result, categories, brands, info] = await Promise.all([
    searchProducts({ query: f.query, categoryId: f.categoryId, brandId: f.brandId, sort: f.sort, page: f.page, size: PAGE_SIZE }),
    fetchCategories(),
    fetchBrands(),
    fetchCategoryBrands(),
  ]);
  const { brandOptions, categoryCounts } = brandFilter(brands ?? [], info ?? [], f.categoryId);

  const category = categories?.find((c) => c.id === f.categoryId);
  const brand = brands?.find((b) => b.id === f.brandId);
  const title = f.query ? `Results for “${f.query}”` : (category?.name ?? brand?.name ?? "All products");
  const hasFilters = Boolean(f.query || f.categoryId || f.brandId);

  const chips = [
    f.query && { label: `“${f.query}”`, href: hrefWith(f, { query: undefined }) },
    category && { label: category.name, href: hrefWith(f, { categoryId: undefined }) },
    brand && { label: brand.name, href: hrefWith(f, { brandId: undefined }) },
  ].filter(Boolean) as { label: string; href: string }[];

  return (
    <div className="grid gap-8 lg:grid-cols-[15rem_1fr]">
      <aside className="hidden lg:block" aria-label="Filters">
        <Sidebar f={f} categories={categories ?? []} brands={brandOptions} counts={categoryCounts} />
      </aside>

      <div className="min-w-0">
        <div className="flex flex-wrap items-end justify-between gap-4 border-b border-line pb-5">
          <div>
            <h1 className="text-2xl font-extrabold text-navy sm:text-3xl">{title}</h1>
            {result && (
              <p className="mt-1 text-sm text-subtle">
                {result.totalElements} product{result.totalElements === 1 ? "" : "s"}
              </p>
            )}
          </div>
          <SortSelect />
        </div>

        {/* Mobile filters: collapsible, no JS needed. */}
        <details className="mt-4 rounded-lg border border-line lg:hidden">
          <summary className="flex cursor-pointer list-none items-center gap-2 px-4 py-3 text-sm font-semibold text-navy">
            <SlidersHorizontal className="size-4" aria-hidden /> Filters
          </summary>
          <div className="border-t border-line p-4">
            <Sidebar f={f} categories={categories ?? []} brands={brandOptions} counts={categoryCounts} />
          </div>
        </details>

        {chips.length > 0 && (
          <div className="mt-4 flex flex-wrap items-center gap-2">
            {chips.map((c) => (
              <Link key={c.label} href={c.href} className="inline-flex items-center gap-1.5 rounded-full bg-surface px-3 py-1 text-xs font-medium text-ink ring-1 ring-line hover:ring-navy/30">
                {c.label} <X className="size-3" aria-label="Remove filter" />
              </Link>
            ))}
            <Link href="/products" className="text-xs font-semibold text-orange-dark hover:underline">
              Clear all
            </Link>
          </div>
        )}

        <div className="mt-6">
          {result === null ? (
            <ErrorState description="Products couldn't be loaded right now. Please refresh in a moment." />
          ) : result.content.length === 0 ? (
            <EmptyState
              icon={SearchX}
              title="No products found"
              description={hasFilters ? "Try a different search term or remove a filter." : "Products will appear here once they're added to the catalogue."}
              action={
                hasFilters && (
                  <Link href="/products" className={buttonVariants({ variant: "outline" })}>
                    Clear filters
                  </Link>
                )
              }
            />
          ) : (
            <>
              <ProductGrid products={result.content} priorityCount={4} />
              <Pagination
                className="mt-10"
                page={result.pageNo}
                totalPages={result.totalPages}
                linkBase={{
                  pathname: "/products",
                  query: {
                    query: f.query,
                    categoryId: f.categoryId?.toString(),
                    brandId: f.brandId?.toString(),
                    sort: f.sort !== "newest" ? f.sort : undefined,
                  },
                }}
              />
            </>
          )}
        </div>
      </div>
    </div>
  );
}

export default function ProductsPage({ searchParams }: PageProps<"/products">) {
  return (
    <div className="container-page py-8 sm:py-10">
      <Suspense
        fallback={
          <div className="grid gap-8 lg:grid-cols-[15rem_1fr]">
            <div className="hidden space-y-2 lg:block">
              {Array.from({ length: 8 }, (_, i) => (
                <Skeleton key={i} className="h-7" />
              ))}
            </div>
            <div>
              <Skeleton className="mb-6 h-9 w-64" />
              <ProductGridSkeleton count={12} />
            </div>
          </div>
        }
      >
        <Results searchParams={searchParams} />
      </Suspense>
    </div>
  );
}
