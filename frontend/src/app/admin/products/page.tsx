"use client";

import { useQuery } from "@tanstack/react-query";
import { Plus, Search } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { ProductFormDialog } from "@/components/admin/product-form-dialog";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Pagination } from "@/components/common/pagination";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { catalogApi } from "@/lib/api/endpoints";
import { formatPrice } from "@/lib/utils/format";

export default function AdminProductsPage() {
  const router = useRouter();
  const [term, setTerm] = useState("");
  const [query, setQuery] = useState("");
  const [page, setPage] = useState(0);
  const [creating, setCreating] = useState(false);

  const { data, isLoading, isError } = useQuery({
    queryKey: ["admin-products", query, page],
    queryFn: ({ signal }) => catalogApi.search({ query: query || undefined, page, size: 20, sort: "newest" }, signal),
    placeholderData: (prev) => prev,
  });

  return (
    <>
      <AdminPageHeader
        title="Products & variants"
        description="Products are the catalogue entry; each variant is a sellable brand/size/SKU with its own price and stock."
        crumbs={[{ href: "/admin/products", label: "Products" }]}
        actions={
          <Button onClick={() => setCreating(true)}>
            <Plus aria-hidden /> New product
          </Button>
        }
      />

      <form
        className="mb-4 flex max-w-md gap-2"
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setQuery(term.trim());
        }}
      >
        <label htmlFor="product-search" className="sr-only">
          Search products
        </label>
        <Input id="product-search" placeholder="Search by product name" value={term} onChange={(e) => setTerm(e.target.value)} className="h-10 bg-white" />
        <Button type="submit" variant="outline" size="lg">
          <Search aria-hidden /> Search
        </Button>
      </form>
      <p className="mb-4 text-xs text-subtle">Shows active products. Deactivated products are hidden by Product Service&apos;s catalogue search and can&apos;t be listed here.</p>

      <AdminTable head={["", "Product", "Category", "Variants", "From"]}>
        {isLoading ? (
          <TableMessage colSpan={5}>Loading…</TableMessage>
        ) : isError ? (
          <TableMessage colSpan={5}>Couldn&apos;t load products.</TableMessage>
        ) : !data?.content.length ? (
          <TableMessage colSpan={5}>{query ? "No products match that search." : "No products yet — create the first one."}</TableMessage>
        ) : (
          data.content.map((p) => (
            <tr key={p.id} className="cursor-pointer hover:bg-surface/60" onClick={() => router.push(`/admin/products/${p.id}`)}>
              <Td className="w-14">
                <span className="relative block size-10 overflow-hidden rounded-md bg-surface">
                  {p.imageUrls?.[0] && <Image src={p.imageUrls[0]} alt="" fill sizes="40px" className="object-contain p-1" />}
                </span>
              </Td>
              <Td>
                <Link href={`/admin/products/${p.id}`} className="font-semibold text-navy hover:underline" onClick={(e) => e.stopPropagation()}>
                  {p.name}
                </Link>
              </Td>
              <Td className="text-subtle">{p.categoryName}</Td>
              <Td className="tabular-nums">{p.variantCount}</Td>
              <Td className="font-semibold tabular-nums">{formatPrice(p.lowestPrice)}</Td>
            </tr>
          ))
        )}
      </AdminTable>
      {data && <Pagination className="mt-6" page={data.pageNo} totalPages={data.totalPages} onPageChange={setPage} />}

      <ProductFormDialog open={creating} onOpenChange={setCreating} onSaved={(p) => router.push(`/admin/products/${p.id}`)} />
    </>
  );
}
