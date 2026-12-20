import { ArrowRight, BadgeCheck, Cable, Fan, Headset, Lightbulb, Plug, ReceiptText, ShieldCheck, Truck, Zap } from "lucide-react";
import Link from "next/link";
import { Suspense } from "react";
import { SectionHeading } from "@/components/common/section-heading";
import { EmptyState, ErrorState } from "@/components/common/states";
import { ProductGrid, ProductGridSkeleton } from "@/components/products/product-card";
import { CategoryTile } from "@/components/products/category-tile";
import { buttonVariants } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { BrandLogo } from "@/components/products/brand-logo";
import { fetchBrands, fetchCategories, fetchCategoryBrands, searchProducts } from "@/lib/server/catalog";
import { SITE } from "@/lib/site";
import { cn } from "@/lib/utils";

/**
 * Quick-shop tiles in the hero. Each links to the real catalogue category whose
 * name contains one of its keywords (so "Fans" finds "Fans And Coolers");
 * if no such category exists yet, it falls back to a product search.
 */
const HERO_TILES = [
  { icon: Cable, label: "Wires & Cables", keywords: ["wire", "cable"] },
  { icon: Plug, label: "Switches & Sockets", keywords: ["switch", "socket"] },
  { icon: Lightbulb, label: "LED Lighting", keywords: ["led", "light"] },
  { icon: Fan, label: "Fans", keywords: ["fan"] },
  { icon: ShieldCheck, label: "MCB & RCCB", keywords: ["mcb", "rccb", "switchgear"] },
  { icon: Zap, label: "Accessories", keywords: ["accessor"] },
];

function HeroTileList({ hrefs }: { hrefs: string[] }) {
  return (
    <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3" aria-label="Shop popular categories">
      {HERO_TILES.map(({ icon: Icon, label }, i) => (
        <li key={label}>
          <Link
            href={hrefs[i]}
            className={cn(
              "group flex aspect-square flex-col justify-between rounded-xl border border-white/10 bg-white/[0.04] p-4 backdrop-blur-sm transition",
              "hover:-translate-y-0.5 hover:border-orange/50 hover:bg-orange/10 focus-visible:ring-2 focus-visible:ring-orange focus-visible:outline-none",
              i === 0 && "border-orange/40 bg-orange/10",
            )}
          >
            <Icon className={cn("size-8 transition-colors group-hover:text-orange", i === 0 ? "text-orange" : "text-white/80")} strokeWidth={1.5} aria-hidden />
            <span className="flex items-center justify-between gap-2 text-sm leading-tight font-semibold">
              {label}
              <ArrowRight className="size-4 shrink-0 opacity-0 transition-opacity group-hover:opacity-100" aria-hidden />
            </span>
          </Link>
        </li>
      ))}
    </ul>
  );
}

const searchHref = (label: string) => `/products?query=${encodeURIComponent(label)}`;

async function HeroTiles() {
  const categories = (await fetchCategories()) ?? [];
  const hrefs = HERO_TILES.map(({ label, keywords }) => {
    const match = categories.find((c) => keywords.some((k) => c.name.toLowerCase().includes(k)));
    return match ? `/products?categoryId=${match.id}` : searchHref(label);
  });
  return <HeroTileList hrefs={hrefs} />;
}

function Hero() {
  return (
    <section className="relative overflow-hidden bg-navy-deep text-white">
      {/* Fine circuit-grid texture */}
      <div
        aria-hidden
        className="absolute inset-0 opacity-[0.07]"
        style={{
          backgroundImage:
            "linear-gradient(to right, #fff 1px, transparent 1px), linear-gradient(to bottom, #fff 1px, transparent 1px)",
          backgroundSize: "44px 44px",
        }}
      />
      <div aria-hidden className="absolute -top-32 -right-24 size-[28rem] rounded-full bg-orange/20 blur-3xl" />
      <div className="container-page relative grid items-center gap-12 py-16 lg:grid-cols-[1.1fr_1fr] lg:py-24">
        <div>
          <p className="inline-flex items-center gap-2 rounded-full border border-white/15 bg-white/5 px-3 py-1 text-xs font-semibold tracking-[0.16em] uppercase">
            <Zap className="size-3.5 text-orange" aria-hidden /> {SITE.tagline}
          </p>
          <h1 className="mt-6 text-4xl leading-[1.08] font-extrabold tracking-tight sm:text-5xl lg:text-6xl">
            Everything Electrical.
            <br />
            <span className="text-orange">One Trusted Store.</span>
          </h1>
          <p className="mt-5 max-w-xl text-base leading-relaxed text-white/75 sm:text-lg">{SITE.description}</p>
          <div className="mt-8 flex flex-wrap gap-3">
            <Link href="/products" className={cn(buttonVariants({ variant: "cta", size: "xl" }), "px-6")}>
              Shop Products <ArrowRight aria-hidden />
            </Link>
            <Link
              href="/categories"
              className={cn(buttonVariants({ variant: "outline", size: "xl" }), "border-white/25 bg-transparent px-6 text-white hover:bg-white/10 hover:text-white")}
            >
              Explore Categories
            </Link>
          </div>
        </div>

        <Suspense fallback={<HeroTileList hrefs={HERO_TILES.map((t) => searchHref(t.label))} />}>
          <HeroTiles />
        </Suspense>
      </div>
    </section>
  );
}

async function CategoriesSection() {
  const [categories, info] = await Promise.all([fetchCategories(), fetchCategoryBrands()]);
  if (categories === null) return <ErrorState description="Categories couldn't be loaded right now." />;
  if (categories.length === 0) return <EmptyState title="Categories coming soon" description="Our catalogue is being set up." />;
  return (
    <ul className="grid grid-cols-2 gap-3 sm:gap-4 md:grid-cols-3 lg:grid-cols-4">
      {categories.slice(0, 8).map((c) => (
        <li key={c.id}>
          <CategoryTile category={c} info={info?.find((i) => i.categoryId === c.id)} />
        </li>
      ))}
    </ul>
  );
}

async function LatestProducts() {
  const page = await searchProducts({ page: 0, size: 8, sort: "newest" });
  if (page === null) return <ErrorState description="Products couldn't be loaded right now." />;
  if (page.content.length === 0) return <EmptyState title="No products yet" description="New products will appear here as soon as they're added." />;
  return <ProductGrid products={page.content} />;
}

async function BrandsSection() {
  const [brands, info] = await Promise.all([fetchBrands(), fetchCategoryBrands()]);
  if (!brands || brands.length === 0) return null;
  // Products per brand (each product sits in one category, so summing per-category counts is exact).
  const productsByBrand = new Map<number, number>();
  for (const c of info ?? []) for (const b of c.brands) productsByBrand.set(b.id, (productsByBrand.get(b.id) ?? 0) + b.productCount);
  const ordered = [...brands].sort((a, b) => (productsByBrand.get(b.id) ?? 0) - (productsByBrand.get(a.id) ?? 0) || a.name.localeCompare(b.name));
  return (
    <section className="border-y border-line bg-surface">
      <div className="container-page py-14">
        <SectionHeading eyebrow="Trusted brands" title="Shop by brand" description="Genuine products from the names electricians rely on." />
        <ul className="grid grid-cols-2 gap-3 sm:grid-cols-3 sm:gap-4 lg:grid-cols-4 xl:grid-cols-5">
          {ordered.slice(0, 15).map((b) => {
            const count = productsByBrand.get(b.id) ?? 0;
            return (
              <li key={b.id}>
                <Link
                  href={`/products?brandId=${b.id}`}
                  className="group flex h-full flex-col overflow-hidden rounded-2xl border border-line bg-white transition duration-200 hover:-translate-y-0.5 hover:border-orange/40 hover:shadow-[0_14px_32px_-16px_rgba(16,47,89,0.35)]"
                  aria-label={`Shop ${b.name}${count ? `, ${count} products` : ""}`}
                >
                  <span className="flex h-32 items-center justify-center bg-gradient-to-b from-white to-surface/60 px-6 sm:h-36">
                    <BrandLogo name={b.name} logoUrl={b.logoUrl} className="h-20 w-full text-2xl transition duration-300 group-hover:scale-105" sizes="220px" />
                  </span>
                  <span className="flex items-center justify-between gap-2 border-t border-line/70 px-4 py-2.5 text-sm">
                    <span className="truncate font-semibold text-ink group-hover:text-navy">{b.name}</span>
                    <span className="shrink-0 text-xs text-subtle">{count ? `${count} product${count === 1 ? "" : "s"}` : "Shop now"}</span>
                  </span>
                </Link>
              </li>
            );
          })}
        </ul>
      </div>
    </section>
  );
}

const REASONS = [
  { icon: BadgeCheck, title: "Quality you can rely on", text: "Products from established brands, listed with their real specifications — size, rating, length and more." },
  { icon: ShieldCheck, title: "Trust built into every order", text: "Prices are checked live at checkout, stock is reserved for you, and you'll never be charged for items we can't supply." },
  { icon: Headset, title: "Service that follows through", text: "Track every order from payment to doorstep, with updates at each step and simple cancellation before dispatch." },
];

const SERVICES = [
  { icon: ReceiptText, title: "GST on every line", text: "Tax shown per item at checkout and on your order." },
  { icon: Truck, title: "Shipment tracking", text: "Courier, tracking number and delivery timeline." },
  { icon: ShieldCheck, title: "Secure accounts", text: "Verified email sign-up and protected sessions." },
  { icon: Zap, title: "Technical details", text: "Compare variants side by side before you buy." },
];

export default function HomePage() {
  return (
    <>
      <Hero />

      <section className="container-page py-14 sm:py-16">
        <SectionHeading eyebrow="Browse" title="Shop by category" href="/categories" linkLabel="All categories" />
        <Suspense
          fallback={
            <div className="grid grid-cols-2 gap-4 md:grid-cols-3 lg:grid-cols-4">
              {Array.from({ length: 8 }, (_, i) => (
                <Skeleton key={i} className="h-72 rounded-2xl" />
              ))}
            </div>
          }
        >
          <CategoriesSection />
        </Suspense>
      </section>

      <section className="container-page pb-14 sm:pb-16">
        <SectionHeading eyebrow="Just in" title="Featured products" description="The latest additions to our catalogue." href="/products" linkLabel="Shop all products" />
        <Suspense fallback={<ProductGridSkeleton />}>
          <LatestProducts />
        </Suspense>
      </section>

      <Suspense fallback={null}>
        <BrandsSection />
      </Suspense>

      <section className="container-page py-14 sm:py-16">
        <SectionHeading eyebrow="Why Devansh Electricals" title="Quality. Trust. Service." className="text-center" />
        <div className="grid gap-4 md:grid-cols-3">
          {REASONS.map(({ icon: Icon, title, text }) => (
            <div key={title} className="rounded-xl border border-line bg-white p-6">
              <div className="flex size-11 items-center justify-center rounded-lg bg-orange/10 text-orange-dark">
                <Icon className="size-5" aria-hidden />
              </div>
              <h3 className="mt-4 text-lg font-bold text-navy">{title}</h3>
              <p className="mt-2 text-sm leading-relaxed text-subtle">{text}</p>
            </div>
          ))}
        </div>
      </section>

      <section className="container-page pb-16">
        <div className="grid gap-8 overflow-hidden rounded-2xl bg-navy p-8 text-white sm:p-10 lg:grid-cols-[1fr_1.4fr] lg:items-center">
          <div>
            <p className="eyebrow">Service you can see</p>
            <h2 className="mt-2 text-2xl font-extrabold sm:text-3xl">From cart to doorstep, fully tracked.</h2>
            <p className="mt-3 text-sm text-white/70">{SITE.secondaryTagline}</p>
            <Link href="/register" className={cn(buttonVariants({ variant: "cta", size: "xl" }), "mt-6")}>
              Create your account <ArrowRight aria-hidden />
            </Link>
          </div>
          <ul className="grid gap-3 sm:grid-cols-2">
            {SERVICES.map(({ icon: Icon, title, text }) => (
              <li key={title} className="flex gap-3 rounded-xl bg-white/[0.06] p-4">
                <Icon className="mt-0.5 size-5 shrink-0 text-orange" aria-hidden />
                <div>
                  <p className="text-sm font-semibold">{title}</p>
                  <p className="mt-0.5 text-xs text-white/65">{text}</p>
                </div>
              </li>
            ))}
          </ul>
        </div>
      </section>
    </>
  );
}
