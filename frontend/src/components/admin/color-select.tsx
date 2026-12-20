"use client";

import { Check, ChevronDown, X } from "lucide-react";
import { useEffect, useId, useRef, useState } from "react";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";
import { COLOR_OPTIONS, isLightSwatch, swatchFor } from "@/lib/utils/colors";

function Swatch({ name, className }: { name: string; className?: string }) {
  const hex = swatchFor(name);
  if (!hex) return <span className={cn("rounded border border-dashed border-slate-300 bg-white", className)} aria-hidden />;
  return <span className={cn("rounded", isLightSwatch(hex) ? "border border-slate-300" : "border border-black/10", className)} style={{ background: hex }} aria-hidden />;
}

/**
 * Colour picker for product variants: a dropdown of colour swatches, plus
 * "custom" for any other colour name. The value is the colour name (what the
 * storefront shows and turns into a swatch).
 */
export function ColorSelect({
  id,
  value,
  onChange,
  invalid,
}: {
  id: string;
  value: string;
  onChange: (v: string) => void;
  invalid?: boolean;
}) {
  const [open, setOpen] = useState(false);
  const [custom, setCustom] = useState("");
  const listId = useId();
  const ref = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (!open) return;
    const close = (e: MouseEvent) => {
      if (ref.current && !ref.current.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", close);
    return () => document.removeEventListener("mousedown", close);
  }, [open]);

  const choose = (v: string) => {
    onChange(v);
    setOpen(false);
    setCustom("");
  };
  // Title-case so "sky blue" and "Sky Blue" are one colour on the storefront.
  const applyCustom = () => {
    if (custom.trim()) choose(custom.trim().replace(/\b\w/g, (ch) => ch.toUpperCase()));
  };

  return (
    <div ref={ref} className="relative">
      <button
        id={id}
        type="button"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={listId}
        onClick={() => setOpen((o) => !o)}
        onKeyDown={(e) => e.key === "Escape" && setOpen(false)}
        className={cn(
          "flex h-10 w-full items-center gap-2.5 rounded-lg border border-input bg-white px-3 text-left text-sm outline-none transition-colors",
          "focus-visible:border-navy focus-visible:ring-3 focus-visible:ring-navy/15",
          invalid && "border-error",
        )}
      >
        {value ? (
          <>
            <Swatch name={value} className="size-5 shrink-0" />
            <span className="flex-1 truncate text-ink">{value}</span>
          </>
        ) : (
          <span className="flex-1 text-muted-foreground">No colour</span>
        )}
        {value && (
          <span
            role="button"
            tabIndex={-1}
            aria-label="Clear colour"
            onClick={(e) => { e.stopPropagation(); onChange(""); }}
            className="rounded p-0.5 text-subtle hover:bg-surface hover:text-ink"
          >
            <X className="size-3.5" aria-hidden />
          </span>
        )}
        <ChevronDown className="size-4 shrink-0 text-subtle" aria-hidden />
      </button>

      {open && (
        <div className="absolute z-30 mt-1 w-full rounded-lg border border-line bg-white p-2 shadow-lg">
          <ul id={listId} role="listbox" aria-label="Colours" className="grid max-h-64 grid-cols-2 gap-1 overflow-y-auto sm:grid-cols-3">
            {COLOR_OPTIONS.map((c) => {
              const on = value.toLowerCase() === c.toLowerCase();
              return (
                <li key={c} role="option" aria-selected={on}>
                  <button
                    type="button"
                    onClick={() => choose(c)}
                    className={cn("flex w-full items-center gap-2 rounded-md px-2 py-1.5 text-left text-sm hover:bg-surface", on && "bg-navy/[0.06] font-semibold text-navy")}
                  >
                    <Swatch name={c} className="size-5 shrink-0" />
                    <span className="flex-1 truncate">{c}</span>
                    {on && <Check className="size-3.5 shrink-0" aria-hidden />}
                  </button>
                </li>
              );
            })}
          </ul>
          {/* Not a <form>: this sits inside the variant form, and forms can't nest. */}
          <div className="mt-2 flex gap-1.5 border-t border-line pt-2">
            <Input aria-label="Custom colour name" placeholder="Other colour, e.g. Sky Blue" value={custom} maxLength={60}
              onChange={(e) => setCustom(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Enter") {
                  e.preventDefault();
                  if (custom.trim()) applyCustom();
                }
              }}
              className="h-8 text-sm" />
            <button type="button" onClick={applyCustom} className="rounded-md bg-navy px-3 text-xs font-semibold text-white disabled:opacity-40" disabled={!custom.trim()}>
              Use
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
