import type { Metadata } from "next";
import Link from "next/link";
import { notFound } from "next/navigation";
import { ChevronRight } from "lucide-react";
import { Suspense } from "react";
import { formatPrice } from "@/lib/utils/format";
import { SectionHeading } from "@/components/common/section-heading";
import { BestsellerBadge } from "@/components/products/bestseller-badge";
import { ProductGallery } from "@/components/products/product-gallery";
import { ProductGrid } from "@/components/products/product-card";
import { PurchasePanel } from "@/components/products/purchase-panel";
import { Skeleton } from "@/components/ui/skeleton";
import { fetchProduct, fetchRelated } from "@/lib/server/catalog";
import type { ProductVariant } from "@/types/api";

type Props = PageProps<"/products/[id]/[[...slug]]">;

function parseId(raw: string): number | null {
  const id = Number(raw);
  return Number.isInteger(id) && id > 0 ? id : null;
}

export async function generateMetadata({ params }: Props): Promise<Metadata> {
  const id = parseId((await params).id);
  const product = id ? await fetchProduct(id) : null;
  if (!product) return { title: "Product not found" };
  const prices = product.variants.map((v) => v.effectivePrice ?? v.price);
  const from = prices.length ? Math.min(...prices) : null;
  const description =
    product.description?.slice(0, 155) ??
    `${product.name} in ${product.categoryName}${from !== null ? `, from ${formatPrice(from)}` : ""}.`;
  return {
    title: product.name,
    description,
    alternates: { canonical: `/products/${product.id}` },
    openGraph: {
      title: product.name,
      description,
      type: "website",
      images: product.imageUrls?.[0] ? [{ url: product.imageUrls[0] }] : undefined,
    },
  };
}

/** All active options side by side — how electricians compare sizes and brands. */
function OptionsTable({ variants }: { variants: ProductVariant[] }) {
  const active = variants.filter((v) => v.status === "ACTIVE");
  if (active.length < 2) return null;
  return (
    <section className="mt-14">
      <SectionHeading title="Compare all options" />
      <div className="overflow-x-auto rounded-xl border border-line">
        <table className="w-full min-w-[40rem] text-sm">
          <thead className="bg-surface text-left text-xs tracking-wider text-subtle uppercase">
            <tr>
              <th className="px-4 py-3 font-semibold">Brand</th>
              <th className="px-4 py-3 font-semibold">Size</th>
              <th className="px-4 py-3 font-semibold">Colour</th>
              <th className="px-4 py-3 font-semibold">Unit</th>
              <th className="px-4 py-3 font-semibold">SKU</th>
              <th className="px-4 py-3 text-right font-semibold">Price</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-line">
            {active.map((v) => (
              <tr key={v.id} className="bg-white">
                <td className="px-4 py-3 font-medium text-ink">{v.brandName}</td>
                <td className="px-4 py-3">{v.size ?? "—"}</td>
                <td className="px-4 py-3">{v.color ?? "—"}</td>
                <td className="px-4 py-3">{v.unit ?? "—"}</td>
                <td className="px-4 py-3 font-mono text-xs">{v.sku}</td>
                <td className="px-4 py-3 text-right font-semibold text-navy tabular-nums">{formatPrice(v.effectivePrice ?? v.price)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </section>
  );
}

async function Related({ id }: { id: number }) {
  const related = await fetchRelated(id, 4);
  if (!related || related.length === 0) return null;
  return (
    <section className="mt-16">
      <SectionHeading eyebrow="You may also need" title="Related products" />
      <ProductGrid products={related} />
    </section>
  );
}

async function ProductDetail({ params }: { params: Props["params"] }) {
  const id = parseId((await params).id);
  if (!id) notFound();
  const product = await fetchProduct(id);
  if (!product) notFound();

  return (
    <>
      <nav aria-label="Breadcrumb" className="flex flex-wrap items-center gap-1 text-xs text-subtle">
        <Link href="/" className="hover:text-navy">Home</Link>
        <ChevronRight className="size-3" aria-hidden />
        <Link href={`/products?categoryId=${product.categoryId}`} className="hover:text-navy">{product.categoryName}</Link>
        <ChevronRight className="size-3" aria-hidden />
        <span className="truncate text-ink" aria-current="page">{product.name}</span>
      </nav>

      <div className="mt-6 grid gap-10 lg:grid-cols-2 lg:gap-14">
        <ProductGallery images={product.imageUrls ?? []} name={product.name} />
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <p className="eyebrow">{product.categoryName}</p>
            <BestsellerBadge productId={product.id} size="md" />
          </div>
          <h1 className="mt-2 text-2xl leading-tight font-extrabold text-navy sm:text-3xl">{product.name}</h1>
          {product.description && <p className="mt-4 text-sm leading-relaxed text-subtle">{product.description}</p>}
          <div className="mt-6 border-t border-line pt-6">
            {/* useSearchParams inside → needs its own boundary */}
            <Suspense fallback={<Skeleton className="h-64 w-full" />}>
              <PurchasePanel variants={product.variants} />
            </Suspense>
          </div>
        </div>
      </div>

      <OptionsTable variants={product.variants} />

      <Suspense fallback={null}>
        <Related id={product.id} />
      </Suspense>
    </>
  );
}

export default function ProductPage({ params }: Props) {
  return (
    <div className="container-page py-8 sm:py-10">
      <Suspense
        fallback={
          <div className="grid gap-10 lg:grid-cols-2">
            <Skeleton className="aspect-square w-full rounded-xl" />
            <div className="space-y-4">
              <Skeleton className="h-4 w-24" />
              <Skeleton className="h-9 w-3/4" />
              <Skeleton className="h-20 w-full" />
              <Skeleton className="h-10 w-40" />
            </div>
          </div>
        }
      >
        <ProductDetail params={params} />
      </Suspense>
    </div>
  );
}
