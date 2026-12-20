"use client";

import { Check } from "lucide-react";
import { cn } from "@/lib/utils";
import { isLightSwatch, swatchFor } from "@/lib/utils/colors";
import type { ProductVariant } from "@/types/api";

type Dim = "brandName" | "size" | "color";
const LABEL: Record<Dim, string> = { brandName: "Brand", size: "Size", color: "Colour" };

const distinct = (variants: ProductVariant[], d: Dim) =>
  [...new Set(variants.map((v) => v[d]).filter((x): x is string => Boolean(x && x.trim())))];

/**
 * Choose a variant by its attributes — brand, size and colour as separate
 * rows of chips (colour as swatches), like picking a wire's sq mm and colour.
 * Picking a value keeps the other choices when that combination exists,
 * otherwise jumps to the first variant that has the value. Combinations that
 * don't exist with the current choices are shown faded.
 *
 * Returns null when variants don't differ by any of these attributes, so the
 * caller can fall back to a plain list.
 */
export function VariantChooser({
  variants,
  selected,
  onChoose,
}: {
  variants: ProductVariant[];
  selected: ProductVariant;
  onChoose: (id: number) => void;
}) {
  const dims = (["brandName", "size", "color"] as Dim[]).filter((d) => distinct(variants, d).length > 1);
  if (dims.length === 0) return null;

  const pick = (d: Dim, value: string) => {
    const others = dims.filter((x) => x !== d);
    const exact = variants.find((v) => v[d] === value && others.every((o) => v[o] === selected[o]));
    const fallback = variants.find((v) => v[d] === value);
    const next = exact ?? fallback;
    if (next) onChoose(next.id);
  };
  const available = (d: Dim, value: string) => {
    const others = dims.filter((x) => x !== d);
    return variants.some((v) => v[d] === value && others.every((o) => v[o] === selected[o]));
  };

  return (
    <div className="space-y-4">
      {dims.map((d) => {
        const values = distinct(variants, d);
        return (
          <fieldset key={d}>
            <legend className="text-sm font-bold text-navy">
              {LABEL[d]}: <span className="font-semibold text-ink">{selected[d] ?? "—"}</span>
            </legend>
            <div className="mt-2 flex flex-wrap gap-2" role="radiogroup" aria-label={LABEL[d]}>
              {values.map((value) => {
                const isOn = selected[d] === value;
                const ok = available(d, value);
                const hex = d === "color" ? swatchFor(value) : null;
                const priceHint = d !== "color" ? priceFor(variants, d, value) : null;
                if (hex) {
                  const light = isLightSwatch(hex);
                  return (
                    <button
                      key={value}
                      type="button"
                      role="radio"
                      aria-checked={isOn}
                      aria-label={value}
                      title={value}
                      onClick={() => pick(d, value)}
                      className={cn("group flex w-16 flex-col items-center gap-1 rounded-xl focus-visible:outline-none", !ok && !isOn && "opacity-40")}
                    >
                      <span
                        className={cn(
                          "relative flex size-14 items-center justify-center rounded-xl border-[3px] bg-white p-1 transition group-focus-visible:ring-3 group-focus-visible:ring-navy/30",
                          isOn ? "border-green-600 shadow-[0_6px_16px_-8px_rgba(22,163,74,0.7)]" : "border-line group-hover:border-navy/40",
                        )}
                      >
                        <span className={cn("size-full rounded-lg", light && "border border-slate-300")} style={{ background: hex }} />
                        {isOn && (
                          <Check className={cn("absolute size-6 drop-shadow", light ? "text-ink" : "text-white")} strokeWidth={3} aria-hidden />
                        )}
                      </span>
                      <span className={cn("max-w-full truncate text-[11px]", isOn ? "font-semibold text-ink" : "text-subtle")}>{value}</span>
                    </button>
                  );
                }
                return (
                  <button
                    key={value}
                    type="button"
                    role="radio"
                    aria-checked={isOn}
                    onClick={() => pick(d, value)}
                    className={cn(
                      "min-w-16 rounded-lg border px-3 py-2 text-left text-sm transition focus-visible:outline-none focus-visible:ring-3 focus-visible:ring-navy/20",
                      isOn ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/50",
                      !ok && !isOn && "border-dashed text-subtle",
                    )}
                  >
                    <span className="block font-semibold">{value}</span>
                    {priceHint && <span className={cn("block text-[11px] tabular-nums", isOn ? "text-white/80" : "text-subtle")}>from ₹{priceHint.toLocaleString("en-IN")}</span>}
                  </button>
                );
              })}
            </div>
          </fieldset>
        );
      })}
    </div>
  );
}

function priceFor(variants: ProductVariant[], d: Dim, value: string): number | null {
  const prices = variants.filter((v) => v[d] === value).map((v) => v.effectivePrice ?? v.price);
  return prices.length ? Math.min(...prices) : null;
}
