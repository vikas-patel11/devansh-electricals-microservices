"use client";

import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ExternalLink, PackagePlus, Pencil, Plus, SlidersHorizontal, Trash2 } from "lucide-react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { toast } from "sonner";
import { ConfirmDialog } from "@/components/common/confirm-dialog";
import { ProductImage } from "@/components/common/product-image";
import { ErrorState } from "@/components/common/states";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { adminApi, catalogApi } from "@/lib/api/endpoints";
import { useVariantStock } from "@/components/products/stock-status";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatPrice, productHref } from "@/lib/utils/format";
import type { ProductVariant } from "@/types/api";
import { AdminPageHeader } from "./admin-shell";
import { ProductFormDialog } from "./product-form-dialog";
import { StockDialog, type StockMode } from "./stock-dialog";
import { AdminTable, TableMessage, Td } from "./table";
import { VariantFormDialog } from "./variant-form-dialog";

function StockCell({ variantId }: { variantId: number }) {
  const { data, isLoading, isError } = useVariantStock(variantId);
  if (isLoading) return <Skeleton className="h-5 w-12" />;
  if (isError || !data) return <span className="text-xs text-subtle">Not tracked yet</span>;
  return (
    <span className="tabular-nums">
      <span className={data.lowStock ? "font-semibold text-error" : "font-semibold"}>{data.availableQuantity}</span>
      {data.reservedQuantity > 0 && <span className="ml-1 text-xs text-subtle">(+{data.reservedQuantity} reserved)</span>}
    </span>
  );
}

export function ProductEditor({ productId }: { productId: number }) {
  const qc = useQueryClient();
  const router = useRouter();
  const product = useQuery({ queryKey: ["admin-product", productId], queryFn: () => catalogApi.product(productId) });
  const [editingProduct, setEditingProduct] = useState(false);
  const [variantDialog, setVariantDialog] = useState<{ open: boolean; variant: ProductVariant | null }>({ open: false, variant: null });
  const [stock, setStock] = useState<{ variant: ProductVariant; mode: StockMode } | null>(null);
  const [removingVariant, setRemovingVariant] = useState<ProductVariant | null>(null);
  const [removingProduct, setRemovingProduct] = useState(false);

  const refresh = () => qc.invalidateQueries({ queryKey: ["admin-product", productId] });

  const deactivateVariant = useMutation({
    mutationFn: (id: number) => adminApi.deactivateVariant(id),
    onSuccess: () => {
      toast.success("Variant deactivated");
      refresh();
    },
    onError: (e) => applyServerErrors(e),
    onSettled: () => setRemovingVariant(null),
  });
  const deactivateProduct = useMutation({
    mutationFn: () => adminApi.deactivateProduct(productId),
    onSuccess: () => {
      toast.success("Product deactivated");
      qc.invalidateQueries({ queryKey: ["admin-products"] });
      router.push("/admin/products");
    },
    onError: (e) => applyServerErrors(e),
    onSettled: () => setRemovingProduct(false),
  });

  if (product.isLoading) return <Skeleton className="h-[30rem] rounded-xl" />;
  if (product.isError || !product.data) {
    return (
      <ErrorState
        title="Product not available"
        description="It may have been deactivated — Product Service only returns active products."
        action={<Link href="/admin/products" className="text-sm font-semibold text-navy hover:underline">Back to products</Link>}
      />
    );
  }

  const p = product.data;
  return (
    <>
      <AdminPageHeader
        title={p.name}
        description={p.categoryName}
        crumbs={[{ href: "/admin/products", label: "Products" }, { href: `/admin/products/${p.id}`, label: p.name }]}
        actions={
          <>
            <Link href={productHref(p.id, p.name)} target="_blank" className="inline-flex h-8 items-center gap-1.5 rounded-lg border border-line bg-white px-2.5 text-sm font-medium hover:bg-surface">
              <ExternalLink className="size-4" aria-hidden /> View in store
            </Link>
            <Button variant="outline" onClick={() => setEditingProduct(true)}>
              <Pencil aria-hidden /> Edit product
            </Button>
            <Button variant="outline" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setRemovingProduct(true)}>
              <Trash2 aria-hidden /> Deactivate
            </Button>
          </>
        }
      />

      <div className="mb-8 grid gap-6 rounded-xl border border-line bg-white p-5 md:grid-cols-[10rem_1fr]">
        <ProductImage src={p.imageUrls?.[0]} alt={p.name} sizes="160px" />
        <div>
          <p className="text-sm leading-relaxed text-ink">{p.description || <span className="text-subtle">No description yet.</span>}</p>
          <p className="mt-3 text-xs text-subtle">{p.imageUrls?.length ?? 0} image(s)</p>
        </div>
      </div>

      <div className="mb-3 flex items-center justify-between">
        <h2 className="text-base font-bold text-navy">Variants</h2>
        <Button onClick={() => setVariantDialog({ open: true, variant: null })}>
          <Plus aria-hidden /> Add variant
        </Button>
      </div>
      <AdminTable head={["SKU", "Brand", "Size / colour", "Price", "GST", "Stock", "Status", ""]} minWidth="60rem">
        {p.variants.length === 0 ? (
          <TableMessage colSpan={8}>No variants yet. Add one to make this product sellable.</TableMessage>
        ) : (
          p.variants.map((v) => (
            <tr key={v.id} className="hover:bg-surface/60">
              <Td className="font-mono text-xs">{v.sku}</Td>
              <Td>{v.brandName}</Td>
              <Td className="text-subtle">{[v.size, v.color].filter(Boolean).join(" · ") || "—"}</Td>
              <Td className="tabular-nums">
                {formatPrice(v.effectivePrice)}
                {v.discountPrice && <span className="block text-xs text-subtle line-through">{formatPrice(v.price)}</span>}
              </Td>
              <Td className="tabular-nums">{v.gstPercentage ?? "—"}%</Td>
              <Td>
                <StockCell variantId={v.id} />
              </Td>
              <Td>
                <StatusBadge label={v.status} tone={v.status === "ACTIVE" ? "success" : "neutral"} />
              </Td>
              <Td className="text-right whitespace-nowrap">
                <Button variant="ghost" size="sm" onClick={() => setStock({ variant: v, mode: "in" })} title="Receive stock">
                  <PackagePlus aria-hidden /> Stock in
                </Button>
                <Button variant="ghost" size="icon-sm" onClick={() => setStock({ variant: v, mode: "adjust" })} aria-label={`Adjust stock for ${v.sku}`}>
                  <SlidersHorizontal />
                </Button>
                <Button variant="ghost" size="icon-sm" onClick={() => setVariantDialog({ open: true, variant: v })} aria-label={`Edit ${v.sku}`}>
                  <Pencil />
                </Button>
                <Button variant="ghost" size="icon-sm" className="text-error hover:bg-red-50 hover:text-error" onClick={() => setRemovingVariant(v)} aria-label={`Deactivate ${v.sku}`}>
                  <Trash2 />
                </Button>
              </Td>
            </tr>
          ))
        )}
      </AdminTable>
      <p className="mt-2 text-xs text-subtle">Only active variants are returned by Product Service; deactivated ones disappear from this list.</p>

      <ProductFormDialog open={editingProduct} onOpenChange={setEditingProduct} product={p} onSaved={() => refresh()} />
      <VariantFormDialog
        open={variantDialog.open}
        onOpenChange={(open) => setVariantDialog((s) => ({ ...s, open }))}
        productId={p.id}
        variant={variantDialog.variant}
        onSaved={refresh}
      />
      {stock && (
        <StockDialog
          variantId={stock.variant.id}
          sku={stock.variant.sku}
          mode={stock.mode}
          open
          onOpenChange={(open) => !open && setStock(null)}
        />
      )}
      <ConfirmDialog
        open={removingVariant !== null}
        onOpenChange={(o) => !o && setRemovingVariant(null)}
        title={`Deactivate ${removingVariant?.sku}?`}
        description="It stops being sellable immediately; customers' carts will drop it. Inventory is marked inactive. Past orders are unaffected."
        confirmLabel="Deactivate"
        destructive
        pending={deactivateVariant.isPending}
        onConfirm={() => removingVariant && deactivateVariant.mutate(removingVariant.id)}
      />
      <ConfirmDialog
        open={removingProduct}
        onOpenChange={setRemovingProduct}
        title={`Deactivate “${p.name}”?`}
        description="The product will be hidden from the storefront. This is a soft delete."
        confirmLabel="Deactivate product"
        destructive
        pending={deactivateProduct.isPending}
        onConfirm={() => deactivateProduct.mutate()}
      />
    </>
  );
}
