"use client";

import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Boxes, History, Loader2, PackagePlus, RefreshCw, Search, Settings2, SlidersHorizontal } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { toast } from "sonner";
import { AdminPageHeader } from "@/components/admin/admin-shell";
import { StockDialog, type StockMode } from "@/components/admin/stock-dialog";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { Field } from "@/components/common/form-controls";
import { Pagination } from "@/components/common/pagination";
import { StatusBadge } from "@/components/common/status-badge";
import { Button } from "@/components/ui/button";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Skeleton } from "@/components/ui/skeleton";
import { catalogApi, inventoryApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { applyServerErrors } from "@/lib/utils/form-errors";
import { formatDate } from "@/lib/utils/format";
import type { Tone } from "@/lib/utils/status";
import type { Inventory, InventoryFilter, StockMovement, StockMovementType } from "@/types/api";

// ─────────────────────────────────────────────────────────────── labels

const FILTERS: { value: InventoryFilter; label: string }[] = [
  { value: "ALL", label: "All" },
  { value: "IN_STOCK", label: "In stock" },
  { value: "LOW", label: "Low stock" },
  { value: "OUT", label: "Out of stock" },
  { value: "INACTIVE", label: "Inactive" },
];

const MOVEMENT: Record<StockMovementType, { label: string; tone: Tone; sign: "+" | "−" | "" }> = {
  STOCK_IN: { label: "Stock received", tone: "success", sign: "+" },
  ADJUSTMENT_INCREASE: { label: "Adjustment", tone: "info", sign: "+" },
  ADJUSTMENT_DECREASE: { label: "Adjustment", tone: "warning", sign: "−" },
  RESERVED: { label: "Reserved for order", tone: "neutral", sign: "" },
  RESERVATION_RELEASED: { label: "Reservation released", tone: "info", sign: "" },
  RESERVATION_CONFIRMED: { label: "Sold", tone: "danger", sign: "−" },
  CANCELLATION_RESTOCK: { label: "Returned (order cancelled)", tone: "success", sign: "+" },
};

function stockStatus(s: Inventory): { label: string; tone: Tone } {
  if (!s.active) return { label: "Inactive", tone: "neutral" };
  if (s.availableQuantity <= 0) return { label: "Out of stock", tone: "danger" };
  if (s.availableQuantity <= s.lowStockThreshold) return { label: "Low stock", tone: "warning" };
  return { label: "In stock", tone: "success" };
}

// ─────────────────────────────────────────────────────────────── pieces

function SummaryCard({ label, value, loading, tone, active, onClick }: { label: string; value?: number; loading: boolean; tone?: "red" | "amber" | "green"; active?: boolean; onClick?: () => void }) {
  const toneCls = tone === "red" ? "text-error" : tone === "amber" ? "text-amber-700" : tone === "green" ? "text-green-700" : "text-ink";
  const Comp = onClick ? "button" : "div";
  return (
    <Comp
      type={onClick ? "button" : undefined}
      onClick={onClick}
      className={cn(
        "rounded-xl border border-line bg-white p-4 text-left",
        onClick && "transition hover:border-navy/30 hover:shadow-sm focus-visible:ring-2 focus-visible:ring-navy/30 focus-visible:outline-none",
        active && "border-navy ring-1 ring-navy",
      )}
    >
      <p className="text-xs font-medium text-subtle">{label}</p>
      {loading ? <Skeleton className="mt-2 h-7 w-14" /> : <p className={cn("mt-1 font-heading text-2xl font-extrabold tabular-nums", toneCls)}>{value?.toLocaleString("en-IN") ?? "—"}</p>}
    </Comp>
  );
}

function ThresholdDialog({ item, onClose }: { item: Inventory; onClose: () => void }) {
  const qc = useQueryClient();
  const [value, setValue] = useState(String(item.lowStockThreshold));
  const [hsn, setHsn] = useState(item.hsnCode ?? "");
  const [error, setError] = useState<string | null>(null);
  const save = useMutation({
    mutationFn: async (n: number) => {
      if ((item.hsnCode ?? "") !== hsn.trim()) await inventoryApi.setDetails(item.variantId, { hsnCode: hsn.trim() });
      return inventoryApi.setThreshold(item.variantId, n);
    },
    onSuccess: (inv) => {
      qc.setQueryData(["stock", item.variantId], inv);
      qc.invalidateQueries({ queryKey: ["admin", "inventory"] });
      qc.invalidateQueries({ queryKey: ["admin", "low-stock"] });
      toast.success(`Saved — low-stock level ${inv.lowStockThreshold}${inv.hsnCode ? `, HSN ${inv.hsnCode}` : ""}`);
      onClose();
    },
    onError: (e) => setError(applyServerErrors(e)),
  });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-sm">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Item settings</DialogTitle>
          <DialogDescription>
            <span className="font-mono">{item.sku}</span>: low-stock alert level, and the HSN code printed on GST invoices.
          </DialogDescription>
        </DialogHeader>
        <form
          className="space-y-4"
          onSubmit={(e) => {
            e.preventDefault();
            const n = Number(value);
            if (!Number.isInteger(n) || n < 0) return setError("Enter a whole number, 0 or more");
            if (hsn.trim() && !/^[0-9]{4,8}$/.test(hsn.trim())) return setError("HSN code is 4 to 8 digits, e.g. 8544");
            setError(null);
            save.mutate(n);
          }}
        >
          <Field id="threshold" label="Low-stock level" hint="Flag as low stock at this quantity or below">
            <Input id="threshold" type="number" min={0} step={1} value={value} onChange={(e) => setValue(e.target.value)} autoFocus />
          </Field>
          <Field id="hsn" label="HSN code" hint="e.g. 8544 wires & cables, 8414 fans, 8536 switches, 9405 lights" error={error ?? undefined}>
            <Input id="hsn" inputMode="numeric" value={hsn} maxLength={8} onChange={(e) => setHsn(e.target.value)} aria-invalid={!!error} />
          </Field>
          <div className="flex justify-end gap-2">
            <Button type="button" variant="outline" onClick={onClose}>
              Cancel
            </Button>
            <Button type="submit" disabled={save.isPending}>
              {save.isPending && <Loader2 className="animate-spin" aria-hidden />} Save
            </Button>
          </div>
        </form>
      </DialogContent>
    </Dialog>
  );
}

function MovementRow({ m, showVariant }: { m: StockMovement; showVariant?: boolean }) {
  const meta = MOVEMENT[m.type] ?? { label: m.type, tone: "neutral" as Tone, sign: "" as const };
  return (
    <tr className="hover:bg-surface/60">
      <Td className="whitespace-nowrap text-subtle">{formatDate(m.createdAt, true)}</Td>
      {showVariant && <Td className="tabular-nums">#{m.variantId}</Td>}
      <Td>
        <StatusBadge label={meta.label} tone={meta.tone} />
      </Td>
      <Td className="font-semibold tabular-nums">
        {meta.sign}
        {m.quantity}
      </Td>
      <Td className="whitespace-nowrap">
        {m.referenceOrderId ? (
          <Link href={`/admin/orders/${m.referenceOrderId}`} className="font-medium text-navy hover:underline">
            Order #{m.referenceOrderId}
          </Link>
        ) : (
          <span className="text-subtle">—</span>
        )}
      </Td>
      <Td className="max-w-xs truncate text-subtle">{m.note || "—"}</Td>
    </tr>
  );
}

function HistoryDialog({ item, onClose }: { item: Inventory; onClose: () => void }) {
  const [page, setPage] = useState(0);
  const history = useQuery({
    queryKey: ["admin", "inventory", "movements", item.variantId, page],
    queryFn: () => inventoryApi.movements(item.variantId, page, 10),
    placeholderData: keepPreviousData,
  });
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">Stock history</DialogTitle>
          <DialogDescription>
            <span className="font-mono">{item.sku}</span> · variant #{item.variantId} · {item.availableQuantity} available, {item.reservedQuantity} reserved
          </DialogDescription>
        </DialogHeader>
        <AdminTable head={["When", "Movement", "Qty", "Order", "Note"]} minWidth="40rem">
          {history.isLoading ? (
            <TableMessage colSpan={5}>Loading…</TableMessage>
          ) : history.isError ? (
            <TableMessage colSpan={5}>Couldn&apos;t load the history.</TableMessage>
          ) : !history.data?.content.length ? (
            <TableMessage colSpan={5}>No stock movements yet.</TableMessage>
          ) : (
            history.data.content.map((m) => <MovementRow key={m.id} m={m} />)
          )}
        </AdminTable>
        <Pagination page={page} totalPages={history.data?.totalPages ?? 0} onPageChange={setPage} className="mt-2" />
      </DialogContent>
    </Dialog>
  );
}

// ─────────────────────────────────────────────────────────────── page

const HEAD = ["Product / variant", "SKU", "Available", "Reserved", "Min level", "Status", "Updated", ""];

type Action = { kind: "stock"; item: Inventory; mode: StockMode } | { kind: "threshold"; item: Inventory } | { kind: "history"; item: Inventory };

export default function AdminInventoryPage() {
  const qc = useQueryClient();
  const [searchInput, setSearchInput] = useState("");
  const [search, setSearch] = useState("");
  const [category, setCategory] = useState("");
  const [brand, setBrand] = useState("");
  const [productId, setProductId] = useState("");
  const [variantId, setVariantId] = useState("");
  const [filter, setFilter] = useState<InventoryFilter>("ALL");
  const [page, setPage] = useState(0);
  const [recentPage, setRecentPage] = useState(0);
  const [action, setAction] = useState<Action | null>(null);

  const summary = useQuery({ queryKey: ["admin", "inventory", "summary"], queryFn: inventoryApi.summary });
  const list = useQuery({
    queryKey: ["admin", "inventory", "list", search, category, brand, productId, variantId, filter, page],
    queryFn: () => inventoryApi.list({
      search, category, brand,
      product: products.data?.content.find((item) => String(item.id) === productId)?.name,
      variantId: variantId ? Number(variantId) : undefined,
      filter, page, size: 20,
    }),
    placeholderData: keepPreviousData,
  });
  const categories = useQuery({ queryKey: ["catalog", "categories"], queryFn: catalogApi.categories, staleTime: 5 * 60_000 });
  const brands = useQuery({ queryKey: ["catalog", "brands"], queryFn: catalogApi.brands, staleTime: 5 * 60_000 });
  const products = useQuery({ queryKey: ["catalog", "inventory-products"], queryFn: () => catalogApi.search({ page: 0, size: 100, sort: "name" }), staleTime: 5 * 60_000 });
  const selectedProduct = useQuery({
    queryKey: ["catalog", "product", productId],
    queryFn: () => catalogApi.product(Number(productId)),
    enabled: Boolean(productId),
    staleTime: 5 * 60_000,
  });
  const recent = useQuery({
    queryKey: ["admin", "inventory", "recent", recentPage],
    queryFn: () => inventoryApi.recentMovements(recentPage, 10),
    placeholderData: keepPreviousData,
  });

  const resync = useMutation({
    mutationFn: inventoryApi.resyncFromCatalog,
    onSuccess: (count) => {
      toast.success(`${count} variant(s) sent to inventory. Missing records appear in a few seconds.`);
      // Records are created asynchronously via Kafka; give it a moment, then refresh.
      setTimeout(() => qc.invalidateQueries({ queryKey: ["admin", "inventory"] }), 2500);
    },
    onError: (e) => toast.error(applyServerErrors(e) ?? "Couldn't start the sync"),
  });

  const chooseFilter = (f: InventoryFilter) => {
    setFilter(f);
    setPage(0);
  };
  const s = summary.data;

  return (
    <>
      <AdminPageHeader
        title="Inventory"
        description="Filter stock independently by category, company, product or exact variant. Every row shows its full catalogue identity and live stock."
        crumbs={[{ href: "/admin/inventory", label: "Inventory" }]}
        actions={
          <Button variant="outline" onClick={() => resync.mutate()} disabled={resync.isPending} title="Create inventory records for any product variants that don't have one yet">
            {resync.isPending ? <Loader2 className="animate-spin" aria-hidden /> : <RefreshCw aria-hidden />} Sync from catalog
          </Button>
        }
      />

      <section className="mb-6 grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6" aria-label="Inventory summary">
        <SummaryCard label="Tracked variants" value={s?.trackedVariants} loading={summary.isLoading} active={filter === "ALL"} onClick={() => chooseFilter("ALL")} />
        <SummaryCard label="In stock" value={s?.inStock} loading={summary.isLoading} tone="green" active={filter === "IN_STOCK"} onClick={() => chooseFilter("IN_STOCK")} />
        <SummaryCard label="Low stock" value={s?.lowStock} loading={summary.isLoading} tone="amber" active={filter === "LOW"} onClick={() => chooseFilter("LOW")} />
        <SummaryCard label="Out of stock" value={s?.outOfStock} loading={summary.isLoading} tone="red" active={filter === "OUT"} onClick={() => chooseFilter("OUT")} />
        <SummaryCard label="Units available" value={s?.unitsAvailable} loading={summary.isLoading} />
        <SummaryCard label="Units reserved" value={s?.unitsReserved} loading={summary.isLoading} />
      </section>

      <div className="mb-3 rounded-xl border border-line bg-white p-3">
        <form
          className="flex w-full max-w-sm gap-2"
          role="search"
          onSubmit={(e) => {
            e.preventDefault();
            setSearch(searchInput.trim());
            setPage(0);
          }}
        >
          <label htmlFor="inv-search" className="sr-only">
            Search inventory
          </label>
          <Input id="inv-search" placeholder="Product, SKU, brand, category or variant" value={searchInput} onChange={(e) => setSearchInput(e.target.value)} className="h-10 bg-white" />
          <Button type="submit" variant="outline" size="lg">
            <Search aria-hidden /> Search
          </Button>
        </form>
        <div className="mt-3 grid gap-2 sm:grid-cols-2 xl:grid-cols-4">
          <select aria-label="Filter by category" value={category} onChange={(e) => { setCategory(e.target.value); setPage(0); }} className="h-10 rounded-md border border-line bg-white px-3 text-sm text-ink">
            <option value="">All categories</option>
            {categories.data?.map((item) => <option key={item.id} value={item.name}>{item.name}</option>)}
          </select>
          <select aria-label="Filter by brand" value={brand} onChange={(e) => { setBrand(e.target.value); setPage(0); }} className="h-10 rounded-md border border-line bg-white px-3 text-sm text-ink">
            <option value="">All brands</option>
            {brands.data?.map((item) => <option key={item.id} value={item.name}>{item.name}</option>)}
          </select>
          <select aria-label="Filter by product" value={productId} onChange={(e) => { setProductId(e.target.value); setVariantId(""); setPage(0); }} className="h-10 rounded-md border border-line bg-white px-3 text-sm text-ink">
            <option value="">All products</option>
            {products.data?.content.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
          </select>
          <select aria-label="Filter by variant" value={variantId} disabled={!productId || selectedProduct.isLoading} onChange={(e) => { setVariantId(e.target.value); setPage(0); }} className="h-10 rounded-md border border-line bg-white px-3 text-sm text-ink disabled:cursor-not-allowed disabled:bg-surface">
            <option value="">{productId ? "All variants of this product" : "Choose a product first"}</option>
            {selectedProduct.data?.variants.map((item) => <option key={item.id} value={item.id}>{[item.brandName, item.size, item.color, item.unit, item.sku].filter(Boolean).join(" · ")}</option>)}
          </select>
        </div>
        <div className="mt-3 flex flex-wrap gap-1.5" role="group" aria-label="Filter by stock status">
          {FILTERS.map((f) => (
            <button
              key={f.value}
              type="button"
              onClick={() => chooseFilter(f.value)}
              aria-pressed={filter === f.value}
              className={cn(
                "h-8 rounded-full border px-3 text-xs font-semibold transition-colors",
                filter === f.value ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30",
              )}
            >
              {f.label}
            </button>
          ))}
        </div>
      </div>

      <AdminTable head={HEAD} minWidth="60rem">
        {list.isLoading ? (
          <TableMessage colSpan={8}>Loading…</TableMessage>
        ) : list.isError ? (
          <TableMessage colSpan={8}>Couldn&apos;t load inventory.</TableMessage>
        ) : !list.data?.content.length ? (
          <TableMessage colSpan={8}>
            {search || filter !== "ALL" ? (
              "Nothing matches this search or filter."
            ) : (
              <span className="inline-flex flex-col items-center gap-2">
                <Boxes className="size-6 text-subtle" aria-hidden />
                No inventory records yet. If you already have products, click <strong>Sync from catalog</strong>.
              </span>
            )}
          </TableMessage>
        ) : (
          list.data.content.map((item) => {
            const st = stockStatus(item);
            return (
              <tr key={item.variantId} className="hover:bg-surface/60">
                <Td>
                  <Link href={`/admin/products/${item.productId}`} className="font-semibold text-navy hover:underline">
                    {item.productName || "Unnamed product"}
                  </Link>
                  <p className="mt-0.5 text-xs text-subtle">{[item.categoryName, item.brandName, item.variantLabel].filter(Boolean).join(" · ") || "Variant details not synced yet"}</p>
                </Td>
                <Td className="font-mono text-xs">{item.sku}<span className="block pt-0.5 text-subtle">#{item.variantId}</span></Td>
                <Td className="font-semibold tabular-nums">{item.availableQuantity}</Td>
                <Td className="tabular-nums text-subtle">{item.reservedQuantity}</Td>
                <Td className="tabular-nums text-subtle">{item.lowStockThreshold}</Td>
                <Td>
                  <StatusBadge label={st.label} tone={st.tone} />
                </Td>
                <Td className="whitespace-nowrap text-subtle">{formatDate(item.updatedAt, true)}</Td>
                <Td className="text-right whitespace-nowrap">
                  <Button variant="ghost" size="sm" onClick={() => setAction({ kind: "stock", item, mode: "in" })}>
                    <PackagePlus aria-hidden /> Stock in
                  </Button>
                  <Button variant="ghost" size="sm" onClick={() => setAction({ kind: "stock", item, mode: "adjust" })}>
                    <SlidersHorizontal aria-hidden /> Adjust
                  </Button>
                  <Button variant="ghost" size="icon-sm" aria-label={`Item settings for ${item.sku}`} title="Low-stock level & HSN code" onClick={() => setAction({ kind: "threshold", item })}>
                    <Settings2 aria-hidden />
                  </Button>
                  <Button variant="ghost" size="icon-sm" aria-label={`Stock history for ${item.sku}`} title="History" onClick={() => setAction({ kind: "history", item })}>
                    <History aria-hidden />
                  </Button>
                </Td>
              </tr>
            );
          })
        )}
      </AdminTable>
      <Pagination page={page} totalPages={list.data?.totalPages ?? 0} onPageChange={setPage} className="mt-4" />

      <h2 className="mt-10 mb-3 text-base font-bold text-navy">Recent stock activity</h2>
      <AdminTable head={["When", "Variant", "Movement", "Qty", "Order", "Note"]} minWidth="48rem">
        {recent.isLoading ? (
          <TableMessage colSpan={6}>Loading…</TableMessage>
        ) : recent.isError ? (
          <TableMessage colSpan={6}>Couldn&apos;t load recent activity.</TableMessage>
        ) : !recent.data?.content.length ? (
          <TableMessage colSpan={6}>No stock movements yet.</TableMessage>
        ) : (
          recent.data.content.map((m) => <MovementRow key={m.id} m={m} showVariant />)
        )}
      </AdminTable>
      <Pagination page={recentPage} totalPages={recent.data?.totalPages ?? 0} onPageChange={setRecentPage} className="mt-4" />

      {action?.kind === "stock" && (
        <StockDialog
          variantId={action.item.variantId}
          sku={action.item.sku}
          mode={action.mode}
          open
          onOpenChange={(open) => {
            if (!open) setAction(null);
          }}
        />
      )}
      {action?.kind === "threshold" && <ThresholdDialog item={action.item} onClose={() => setAction(null)} />}
      {action?.kind === "history" && <HistoryDialog item={action.item} onClose={() => setAction(null)} />}
    </>
  );
}
