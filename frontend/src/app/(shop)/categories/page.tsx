import type { Metadata } from "next";
import { Suspense } from "react";
import { PageTitle } from "@/components/common/section-heading";
import { EmptyState, ErrorState } from "@/components/common/states";
import { CategoryTile } from "@/components/products/category-tile";
import { Skeleton } from "@/components/ui/skeleton";
import { fetchCategories, fetchCategoryBrands } from "@/lib/server/catalog";

export const metadata: Metadata = {
  title: "Shop by category",
  description: "Every electrical category we stock — wires, switches, lighting, fans, circuit protection, fittings and more.",
};

async function CategoryList() {
  const [categories, info] = await Promise.all([fetchCategories(), fetchCategoryBrands()]);
  if (categories === null) return <ErrorState description="Categories couldn't be loaded right now." />;
  if (categories.length === 0) return <EmptyState title="No categories yet" />;
  return (
    <ul className="grid grid-cols-2 gap-3 sm:gap-4 md:grid-cols-3 lg:grid-cols-4">
      {categories.map((c) => (
        <li key={c.id}>
          <CategoryTile category={c} info={info?.find((i) => i.categoryId === c.id)} />
        </li>
      ))}
    </ul>
  );
}

export default function CategoriesPage() {
  return (
    <div className="container-page space-y-8 py-10">
      <PageTitle title="Shop by category" description="Find exactly what your project needs." />
      <Suspense
        fallback={
          <div className="grid grid-cols-2 gap-4 md:grid-cols-3 lg:grid-cols-4">
            {Array.from({ length: 8 }, (_, i) => (
              <Skeleton key={i} className="h-72 rounded-2xl" />
            ))}
          </div>
        }
      >
        <CategoryList />
      </Suspense>
    </div>
  );
}
