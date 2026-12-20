"use client";

import { useQuery } from "@tanstack/react-query";
import { Search } from "lucide-react";
import { useEffect, useId, useRef, useState } from "react";
import { Input } from "@/components/ui/input";
import { inventoryApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";
import type { Inventory } from "@/types/api";

/** Name shown for a stocked model: "FR House Wire · 1.5 sq mm · Red". */
export function itemTitle(i: Pick<Inventory, "productName" | "variantLabel" | "sku">): string {
  return [i.productName, i.variantLabel].filter(Boolean).join(" · ") || i.sku;
}

/** Selling price per unit including GST, rounded to paise. */
export function priceInclGst(i: Pick<Inventory, "sellingPrice" | "gstPercentage">): number | null {
  if (i.sellingPrice == null) return null;
  return Math.round(i.sellingPrice * (1 + (i.gstPercentage ?? 18) / 100) * 100) / 100;
}

/**
 * Type-ahead over the stocked models (searches SKU, product and brand).
 * Keyboard: ↑/↓ to move, Enter to pick, Esc to close.
 */
export function VariantPicker({
  onPick,
  placeholder = "Search product, brand or SKU…",
  autoFocus,
  showCost,
}: {
  onPick: (item: Inventory) => void;
  placeholder?: string;
  autoFocus?: boolean;
  /** Purchases show last cost instead of selling price. */
  showCost?: boolean;
}) {
  const [text, setText] = useState("");
  const [term, setTerm] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const listId = useId();
  const inputRef = useRef<HTMLInputElement>(null);

  // Debounce so typing doesn't fire a request per keystroke.
  useEffect(() => {
    const t = setTimeout(() => setTerm(text.trim()), 200);
    return () => clearTimeout(t);
  }, [text]);

  const results = useQuery({
    queryKey: ["admin", "inventory", "picker", term],
    queryFn: () => inventoryApi.list({ search: term, filter: "ALL", page: 0, size: 8 }),
    enabled: term.length > 0,
    staleTime: 10_000,
  });
  const options = results.data?.content ?? [];

  const pick = (item: Inventory) => {
    onPick(item);
    setText("");
    setTerm("");
    setOpen(false);
    setActive(0);
    inputRef.current?.focus();
  };

  return (
    <div className="relative">
      <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-subtle" aria-hidden />
      <Input
        ref={inputRef}
        role="combobox"
        aria-expanded={open && term.length > 0}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-label="Find a product to add"
        autoFocus={autoFocus}
        value={text}
        placeholder={placeholder}
        className="h-11 bg-white pl-9"
        onChange={(e) => {
          setText(e.target.value);
          setOpen(true);
          setActive(0);
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => setTimeout(() => setOpen(false), 150)}
        onKeyDown={(e) => {
          if (!open || options.length === 0) return;
          if (e.key === "ArrowDown") {
            e.preventDefault();
            setActive((a) => (a + 1) % options.length);
          } else if (e.key === "ArrowUp") {
            e.preventDefault();
            setActive((a) => (a - 1 + options.length) % options.length);
          } else if (e.key === "Enter") {
            e.preventDefault();
            pick(options[active]);
          } else if (e.key === "Escape") {
            setOpen(false);
          }
        }}
      />
      {open && term.length > 0 && (
        <ul id={listId} role="listbox" className="absolute z-20 mt-1 max-h-80 w-full overflow-auto rounded-lg border border-line bg-white py-1 shadow-lg">
          {results.isLoading ? (
            <li className="px-3 py-2 text-sm text-subtle">Searching…</li>
          ) : options.length === 0 ? (
            <li className="px-3 py-2 text-sm text-subtle">No stocked product matches “{term}”.</li>
          ) : (
            options.map((o, i) => (
              <li
                key={o.variantId}
                role="option"
                aria-selected={i === active}
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => pick(o)}
                onMouseEnter={() => setActive(i)}
                className={cn("flex cursor-pointer items-center justify-between gap-3 px-3 py-2 text-sm", i === active && "bg-surface")}
              >
                <span className="min-w-0">
                  <span className="block truncate font-medium text-ink">{itemTitle(o)}</span>
                  <span className="block truncate text-xs text-subtle">
                    {[o.brandName, o.sku].filter(Boolean).join(" · ")}
                  </span>
                </span>
                <span className="shrink-0 text-right text-xs">
                  <span className="block font-semibold text-ink tabular-nums">
                    {showCost ? (o.lastPurchaseCost != null ? `Last ${formatPrice(o.lastPurchaseCost)}` : "—") : formatPrice(priceInclGst(o))}
                  </span>
                  <span className={cn("block tabular-nums", o.availableQuantity > 0 ? "text-subtle" : "font-semibold text-error")}>
                    {o.availableQuantity > 0 ? `${o.availableQuantity} in stock` : "Out of stock"}
                  </span>
                </span>
              </li>
            ))
          )}
        </ul>
      )}
    </div>
  );
}
