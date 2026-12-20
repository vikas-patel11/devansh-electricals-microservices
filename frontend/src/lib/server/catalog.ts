import "server-only";
import { cache } from "react";
import { connection } from "next/server";
import { gatewayFetch } from "./gateway";
import type { ApiResponse, Brand, Category, CategoryBrands, PagedResponse, Product, ProductSummary } from "@/types/api";
import type { ProductSearchParams } from "@/lib/api/endpoints";

/**
 * Server-side reads of PUBLIC catalog data, used by Server Components so
 * product pages are rendered with real content (SEO, fast first paint).
 * Uncached on purpose: Product Service already caches in Redis, and keeping
 * these request-time means the build never depends on a running backend.
 * Each returns `null` on failure so pages can render a proper error state.
 */
async function get<T>(path: string): Promise<T | null> {
  await connection(); // request-time data: render inside a <Suspense> boundary
  try {
    const res = await gatewayFetch(path);
    if (!res.ok) return null;
    const body = (await res.json()) as ApiResponse<T>;
    return body.data ?? null;
  } catch {
    return null;
  }
}

// cache(): header, mobile menu and pages can all ask for categories in one request; one gateway call.
export const fetchCategories = cache(() => get<Category[]>("/api/products/categories"));

export const fetchBrands = cache(() => get<Brand[]>("/api/products/brands"));

/** Product count and brands per category. */
export const fetchCategoryBrands = cache(() => get<CategoryBrands[]>("/api/products/category-brands"));

// cache(): generateMetadata and the page body share one fetch.
export const fetchProduct = cache((id: number) => get<Product>(`/api/products/${id}`));

export function fetchRelated(id: number, limit = 8) {
  return get<ProductSummary[]>(`/api/products/${id}/related?limit=${limit}`);
}

export function searchProducts(p: ProductSearchParams) {
  const qs = new URLSearchParams();
  for (const [k, v] of Object.entries(p)) {
    if (v !== undefined && v !== null && v !== "") qs.set(k, String(v));
  }
  return get<PagedResponse<ProductSummary>>(`/api/products?${qs.toString()}`);
}
