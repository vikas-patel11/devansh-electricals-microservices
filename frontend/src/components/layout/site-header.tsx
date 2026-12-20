import Link from "next/link";
import { Suspense } from "react";
import { Logo } from "@/components/common/logo";
import { fetchCategories } from "@/lib/server/catalog";
import { SITE } from "@/lib/site";
import { AccountMenu, CartButton } from "./header-actions";
import { MobileMenu } from "./mobile-menu";
import { SearchBox } from "./search-box";

export function AnnouncementBar() {
  return (
    <div className="bg-navy-deep text-white">
      <div className="container-page flex h-9 items-center justify-center gap-3 text-xs sm:justify-between">
        <p className="font-semibold tracking-[0.18em] uppercase">
          <span className="text-orange">{SITE.tagline.split("|")[0].trim()}</span>
          <span className="text-white/40"> | </span>
          {SITE.tagline.split("|")[1].trim()}
          <span className="text-white/40"> | </span>
          {SITE.tagline.split("|")[2].trim()}
        </p>
        <p className="hidden text-white/70 sm:block">{SITE.secondaryTagline}</p>
      </div>
    </div>
  );
}

async function MobileMenuSlot() {
  const categories = (await fetchCategories()) ?? [];
  return <MobileMenu categories={categories} />;
}

async function CategoryNav() {
  const categories = (await fetchCategories()) ?? [];
  return (
    <>
      <nav aria-label="Categories" className="hidden border-t border-line lg:block">
        <ul className="container-page flex h-11 items-center gap-1 overflow-x-auto text-sm">
          <li>
            <Link href="/products" className="rounded-md px-3 py-1.5 font-semibold text-navy hover:bg-surface">
              All products
            </Link>
          </li>
          {categories.slice(0, 8).map((c) => (
            <li key={c.id}>
              <Link href={`/products?categoryId=${c.id}`} className="rounded-md px-3 py-1.5 whitespace-nowrap text-ink hover:bg-surface hover:text-navy">
                {c.name}
              </Link>
            </li>
          ))}
          {categories.length > 8 && (
            <li>
              <Link href="/categories" className="rounded-md px-3 py-1.5 font-medium text-orange-dark hover:bg-surface">
                More categories
              </Link>
            </li>
          )}
        </ul>
      </nav>
    </>
  );
}

export function SiteHeader() {
  return (
    <header className="sticky top-0 z-40 bg-white/95 backdrop-blur supports-backdrop-filter:bg-white/85">
      <AnnouncementBar />
      <div className="border-b border-line">
        <div className="container-page flex h-[4.5rem] items-center gap-3 lg:gap-8">
          <Suspense fallback={<div className="size-11 lg:hidden" />}>
            <MobileMenuSlot />
          </Suspense>
          <Logo className="shrink-0" />
          <Suspense fallback={<div className="h-11 flex-1" />}>
            <SearchBox className="hidden flex-1 md:block" />
          </Suspense>
          <div className="ml-auto flex items-center gap-1">
            <AccountMenu />
            <CartButton />
          </div>
        </div>
        <div className="container-page pb-3 md:hidden">
          <Suspense fallback={<div className="h-11" />}>
            <SearchBox />
          </Suspense>
        </div>
      </div>
      <Suspense fallback={<div className="hidden h-11 border-t border-line lg:block" />}>
        <CategoryNav />
      </Suspense>
    </header>
  );
}
