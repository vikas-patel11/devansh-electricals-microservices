"use client";

import { useQuery } from "@tanstack/react-query";
import { Plus, UserRound, X } from "lucide-react";
import { useEffect, useId, useState } from "react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";
import type { Party, PartyKind } from "@/types/api";
import { PartyFormDialog } from "./party-form-dialog";

/** Pick a customer account or supplier by name, phone or GSTIN, or add a new one inline. */
export function PartyPicker({
  kind,
  value,
  onChange,
  label,
}: {
  kind: PartyKind;
  value: Party | null;
  onChange: (p: Party | null) => void;
  label: string;
}) {
  const [text, setText] = useState("");
  const [term, setTerm] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);
  const [adding, setAdding] = useState(false);
  const listId = useId();

  useEffect(() => {
    const t = setTimeout(() => setTerm(text.trim()), 200);
    return () => clearTimeout(t);
  }, [text]);

  const results = useQuery({
    queryKey: ["admin", "shop", "parties", kind, "picker", term],
    // Only this kind's accounts: /customers or /suppliers, filtered by type on the server too.
    queryFn: () => shopApi.parties(kind, { search: term, sort: "name", size: 25 }),
    enabled: open,
    staleTime: 10_000,
  });
  const options = results.data?.content ?? [];

  if (value) {
    return (
      <div className="flex items-center justify-between gap-2 rounded-lg border border-line bg-surface/60 px-3 py-2">
        <div className="min-w-0">
          <p className="truncate text-sm font-semibold text-ink">{value.name}</p>
          <p className="truncate text-xs text-subtle">
            {[value.phone, value.gstin].filter(Boolean).join(" · ") || "—"}
            {" · "}
            <span className={cn(value.balance > 0 && "font-semibold text-amber-700")}>
              {kind === "CUSTOMER" ? "Owes" : "You owe"} {formatPrice(value.balance)}
            </span>
          </p>
        </div>
        <Button type="button" variant="ghost" size="icon-sm" aria-label={`Clear ${label}`} onClick={() => onChange(null)}>
          <X aria-hidden />
        </Button>
      </div>
    );
  }

  return (
    <div className="relative">
      <UserRound className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-subtle" aria-hidden />
      <Input
        role="combobox"
        aria-label={label}
        aria-expanded={open}
        aria-controls={listId}
        value={text}
        placeholder={kind === "CUSTOMER" ? "Search customer account…" : "Search supplier…"}
        className="h-9 bg-white pl-9"
        onChange={(e) => { setText(e.target.value); setOpen(true); setActive(0); }}
        onFocus={() => setOpen(true)}
        onBlur={() => setTimeout(() => setOpen(false), 150)}
        onKeyDown={(e) => {
          if (!open || options.length === 0) return;
          if (e.key === "ArrowDown") { e.preventDefault(); setActive((a) => (a + 1) % options.length); }
          else if (e.key === "ArrowUp") { e.preventDefault(); setActive((a) => (a - 1 + options.length) % options.length); }
          else if (e.key === "Enter") { e.preventDefault(); onChange(options[active]); setText(""); setOpen(false); }
          else if (e.key === "Escape") setOpen(false);
        }}
      />
      {open && (
        <ul id={listId} role="listbox" className="absolute z-20 mt-1 max-h-72 w-full overflow-auto rounded-lg border border-line bg-white py-1 shadow-lg">
          <li className="sticky top-0 z-10 border-b border-line bg-white px-3 py-1.5 text-[11px] font-bold tracking-wider text-subtle uppercase" aria-hidden>
            {kind === "CUSTOMER" ? "Customers" : "Suppliers"}
            {results.data && results.data.totalElements > options.length && (
              <span className="ml-1 font-medium normal-case tracking-normal">· showing {options.length} of {results.data.totalElements}, type to narrow</span>
            )}
          </li>
          {results.isLoading ? (
            <li className="px-3 py-2 text-sm text-subtle">Loading…</li>
          ) : results.isError ? (
            <li className="px-3 py-2 text-sm text-error">Couldn&apos;t load the list.</li>
          ) : options.length === 0 ? (
            <li className="px-3 py-2 text-sm text-subtle">
              {term ? `No ${kind === "CUSTOMER" ? "customer" : "supplier"} matches "${term}".` : `No ${kind === "CUSTOMER" ? "customer accounts" : "suppliers"} yet.`}
            </li>
          ) : (
            options.map((o, i) => (
              <li key={o.id} role="option" aria-selected={i === active}
                onMouseDown={(e) => e.preventDefault()}
                onMouseEnter={() => setActive(i)}
                onClick={() => { onChange(o); setText(""); setOpen(false); }}
                className={cn("flex cursor-pointer items-center justify-between gap-3 px-3 py-2 text-sm", i === active && "bg-surface")}>
                <span className="min-w-0">
                  <span className="block truncate font-medium">{o.name}</span>
                  <span className="block truncate text-xs text-subtle">{[o.phone, o.gstin].filter(Boolean).join(" · ")}</span>
                </span>
                <span className={cn("shrink-0 text-xs tabular-nums", o.balance > 0 ? "font-semibold text-amber-700" : "text-subtle")}>{formatPrice(o.balance)}</span>
              </li>
            ))
          )}
          <li>
            <button type="button" onMouseDown={(e) => e.preventDefault()} onClick={() => { setAdding(true); setOpen(false); }}
              className="flex w-full items-center gap-2 border-t border-line px-3 py-2 text-left text-sm font-semibold text-navy hover:bg-surface">
              <Plus className="size-4" aria-hidden /> {text.trim() ? `Add "${text.trim()}" as new ${kind === "CUSTOMER" ? "customer" : "supplier"}` : `New ${kind === "CUSTOMER" ? "customer account" : "supplier"}`}
            </button>
          </li>
        </ul>
      )}
      {adding && <PartyFormDialog kind={kind} initialName={text.trim()} onClose={() => setAdding(false)} onSaved={(p) => { onChange(p); setText(""); }} />}
    </div>
  );
}
