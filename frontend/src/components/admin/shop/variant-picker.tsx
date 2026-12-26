"use client";

import { useQuery } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { useEffect, useId, useRef, useState } from "react";
import { Input } from "@/components/ui/input";
import { catalogApi, inventoryApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";
import type { Inventory } from "@/types/api";

export function itemTitle(i: Pick<Inventory, "productName" | "variantLabel" | "sku">): string {
  return [i.productName, i.variantLabel].filter(Boolean).join(" · ") || i.sku;
}

export function priceInclGst(i: Pick<Inventory, "sellingPrice" | "gstPercentage">): number | null {
  return i.sellingPrice == null ? null : Math.round(i.sellingPrice * (1 + (i.gstPercentage ?? 18) / 100) * 100) / 100;
}

export function VariantPicker({ onPick, placeholder = "Search product, brand or SKU…", autoFocus, showCost, showFilters = false }: {
  onPick: (item: Inventory) => void; placeholder?: string; autoFocus?: boolean; showCost?: boolean; showFilters?: boolean;
}) {
  const [text, setText] = useState(""); const [term, setTerm] = useState(""); const [open, setOpen] = useState(false); const [active, setActive] = useState(0);
  const [category, setCategory] = useState(""); const [brand, setBrand] = useState(""); const [productId, setProductId] = useState(""); const [variantId, setVariantId] = useState("");
  const listId = useId(); const inputRef = useRef<HTMLInputElement>(null);
  useEffect(() => { const timer = setTimeout(() => setTerm(text.trim()), 200); return () => clearTimeout(timer); }, [text]);
  const categories = useQuery({ queryKey: ["catalog", "categories"], queryFn: catalogApi.categories, enabled: showFilters, staleTime: 300_000 });
  const brands = useQuery({ queryKey: ["catalog", "brands"], queryFn: catalogApi.brands, enabled: showFilters, staleTime: 300_000 });
  const products = useQuery({ queryKey: ["catalog", "pos-products"], queryFn: () => catalogApi.search({ page: 0, size: 100, sort: "name" }), enabled: showFilters, staleTime: 300_000 });
  const selectedProduct = useQuery({ queryKey: ["catalog", "product", productId], queryFn: () => catalogApi.product(Number(productId)), enabled: showFilters && Boolean(productId), staleTime: 300_000 });
  const product = products.data?.content.find((item) => String(item.id) === productId)?.name;
  const hasCriteria = Boolean(term || category || brand || productId || variantId);
  const results = useQuery({ queryKey: ["admin", "inventory", "picker", term, category, brand, productId, variantId], queryFn: () => inventoryApi.list({ search: term, category, brand, product, variantId: variantId ? Number(variantId) : undefined, filter: "IN_STOCK", page: 0, size: 12 }), enabled: hasCriteria, staleTime: 10_000 });
  const options = results.data?.content ?? [];
  const filtered = () => { setOpen(true); setActive(0); };
  const pick = (item: Inventory) => { onPick(item); setText(""); setTerm(""); setOpen(false); setActive(0); inputRef.current?.focus(); };

  return <div className="space-y-2">
    {showFilters && <div className="grid gap-2 rounded-xl border border-line bg-surface/60 p-2 sm:grid-cols-2 xl:grid-cols-4">
      <select aria-label="Choose category" value={category} onChange={(e) => { setCategory(e.target.value); filtered(); }} className="h-9 rounded-md border border-line bg-white px-2 text-sm"><option value="">All categories</option>{categories.data?.map((x) => <option key={x.id} value={x.name}>{x.name}</option>)}</select>
      <select aria-label="Choose company" value={brand} onChange={(e) => { setBrand(e.target.value); filtered(); }} className="h-9 rounded-md border border-line bg-white px-2 text-sm"><option value="">All companies</option>{brands.data?.map((x) => <option key={x.id} value={x.name}>{x.name}</option>)}</select>
      <select aria-label="Choose product" value={productId} onChange={(e) => { setProductId(e.target.value); setVariantId(""); filtered(); }} className="h-9 rounded-md border border-line bg-white px-2 text-sm"><option value="">All products</option>{products.data?.content.map((x) => <option key={x.id} value={x.id}>{x.name}</option>)}</select>
      <select aria-label="Choose exact variant" value={variantId} disabled={!productId || selectedProduct.isLoading} onChange={(e) => { setVariantId(e.target.value); filtered(); }} className="h-9 rounded-md border border-line bg-white px-2 text-sm disabled:cursor-not-allowed disabled:bg-surface"><option value="">{productId ? "All variants" : "Choose product first"}</option>{selectedProduct.data?.variants.map((x) => <option key={x.id} value={x.id}>{[x.brandName, x.size, x.color, x.unit, x.sku].filter(Boolean).join(" · ")}</option>)}</select>
    </div>}
    <div className="relative"><Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-subtle" aria-hidden />
      <Input ref={inputRef} role="combobox" aria-expanded={open && hasCriteria} aria-controls={listId} aria-autocomplete="list" aria-label="Find a product to add" autoFocus={autoFocus} value={text} placeholder={placeholder} className="h-11 bg-white pl-9" onChange={(e) => { setText(e.target.value); filtered(); }} onFocus={() => setOpen(true)} onBlur={() => setTimeout(() => setOpen(false), 150)} onKeyDown={(e) => { if (!open || options.length === 0) return; if (e.key === "ArrowDown") { e.preventDefault(); setActive((a) => (a + 1) % options.length); } else if (e.key === "ArrowUp") { e.preventDefault(); setActive((a) => (a - 1 + options.length) % options.length); } else if (e.key === "Enter") { e.preventDefault(); pick(options[active]); } else if (e.key === "Escape") setOpen(false); }} />
      {open && hasCriteria && <ul id={listId} role="listbox" className="absolute z-20 mt-1 max-h-80 w-full overflow-auto rounded-lg border border-line bg-white py-1 shadow-lg">
        {results.isLoading ? <li className="px-3 py-2 text-sm text-subtle">Searching…</li> : options.length === 0 ? <li className="px-3 py-2 text-sm text-subtle">No in-stock product matches these filters.</li> : options.map((item, index) => <li key={item.variantId} role="option" aria-selected={index === active} onMouseDown={(e) => e.preventDefault()} onClick={() => pick(item)} onMouseEnter={() => setActive(index)} className={cn("flex cursor-pointer items-center justify-between gap-3 px-3 py-2 text-sm", index === active && "bg-surface")}><span className="min-w-0"><span className="block truncate font-medium text-ink">{itemTitle(item)}</span><span className="block truncate text-xs text-subtle">{[item.categoryName, item.brandName, item.sku].filter(Boolean).join(" · ")}</span></span><span className="shrink-0 text-right text-xs"><span className="block font-semibold text-ink tabular-nums">{showCost ? (item.lastPurchaseCost != null ? `Last ${formatPrice(item.lastPurchaseCost)}` : "—") : formatPrice(priceInclGst(item))}</span><span className="block tabular-nums text-subtle">{item.availableQuantity} in stock</span></span></li>)}
      </ul>}
    </div>
  </div>;
}
