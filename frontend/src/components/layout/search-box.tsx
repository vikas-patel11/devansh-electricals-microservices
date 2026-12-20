"use client";

import { useQuery } from "@tanstack/react-query";
import { Loader2, Search } from "lucide-react";
import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useId, useRef, useState } from "react";
import { catalogApi } from "@/lib/api/endpoints";
import { formatPrice, productHref } from "@/lib/utils/format";
import { cn } from "@/lib/utils";

function useDebounced<T>(value: T, delay: number): T {
  const [debounced, setDebounced] = useState(value);
  useEffect(() => {
    const t = setTimeout(() => setDebounced(value), delay);
    return () => clearTimeout(t);
  }, [value, delay]);
  return debounced;
}

/** Product search with live suggestions from Product Service's search endpoint (name match, active products only). */
export function SearchBox({ className, autoFocus }: { className?: string; autoFocus?: boolean }) {
  const router = useRouter();
  const params = useSearchParams();
  const [term, setTerm] = useState(params.get("query") ?? "");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const debounced = useDebounced(term.trim(), 250);
  const listId = useId();
  const wrapper = useRef<HTMLDivElement>(null);

  const { data, isFetching } = useQuery({
    queryKey: ["search-suggest", debounced],
    queryFn: ({ signal }) => catalogApi.search({ query: debounced, size: 6, page: 0 }, signal),
    enabled: debounced.length >= 2,
    staleTime: 60_000,
  });
  const suggestions = debounced.length >= 2 ? (data?.content ?? []) : [];

  useEffect(() => {
    const onClick = (e: MouseEvent) => {
      if (!wrapper.current?.contains(e.target as Node)) setOpen(false);
    };
    document.addEventListener("mousedown", onClick);
    return () => document.removeEventListener("mousedown", onClick);
  }, []);

  const submit = (value: string) => {
    setOpen(false);
    const q = value.trim();
    router.push(q ? `/products?query=${encodeURIComponent(q)}` : "/products");
  };

  return (
    <div ref={wrapper} className={cn("relative", className)}>
      <form
        role="search"
        onSubmit={(e) => {
          e.preventDefault();
          if (active >= 0 && suggestions[active]) {
            setOpen(false);
            router.push(productHref(suggestions[active].id, suggestions[active].name));
          } else submit(term);
        }}
      >
        <label htmlFor={`${listId}-input`} className="sr-only">
          Search products
        </label>
        <div className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-3.5 size-4 -translate-y-1/2 text-subtle" aria-hidden />
          <input
            id={`${listId}-input`}
            type="search"
            autoComplete="off"
            autoFocus={autoFocus}
            placeholder="Search wires, switches, LED lights, MCBs…"
            value={term}
            role="combobox"
            aria-expanded={open && suggestions.length > 0}
            aria-controls={listId}
            aria-activedescendant={active >= 0 ? `${listId}-opt-${active}` : undefined}
            onChange={(e) => {
              setTerm(e.target.value);
              setOpen(true);
              setActive(-1);
            }}
            onFocus={() => setOpen(true)}
            onKeyDown={(e) => {
              if (e.key === "ArrowDown") {
                e.preventDefault();
                setActive((a) => Math.min(a + 1, suggestions.length - 1));
              } else if (e.key === "ArrowUp") {
                e.preventDefault();
                setActive((a) => Math.max(a - 1, -1));
              } else if (e.key === "Escape") setOpen(false);
            }}
            className="h-11 w-full rounded-lg border border-line bg-surface pr-24 pl-10 text-sm text-ink outline-none transition placeholder:text-subtle focus:border-navy focus:bg-white focus:ring-3 focus:ring-navy/10"
          />
          {isFetching && <Loader2 className="absolute top-1/2 right-[5.5rem] size-4 -translate-y-1/2 animate-spin text-subtle" aria-hidden />}
          <button
            type="submit"
            className="absolute top-1 right-1 bottom-1 rounded-md bg-navy px-4 text-sm font-semibold text-white transition hover:bg-navy-deep"
          >
            Search
          </button>
        </div>
      </form>

      {open && suggestions.length > 0 && (
        <ul
          id={listId}
          role="listbox"
          className="absolute inset-x-0 top-full z-50 mt-2 overflow-hidden rounded-lg border border-line bg-white py-1 shadow-lg"
        >
          {suggestions.map((p, i) => (
            <li key={p.id} id={`${listId}-opt-${i}`} role="option" aria-selected={i === active}>
              <Link
                href={productHref(p.id, p.name)}
                onClick={() => setOpen(false)}
                className={cn("flex items-center justify-between gap-4 px-4 py-2.5 text-sm hover:bg-surface", i === active && "bg-surface")}
              >
                <span className="min-w-0">
                  <span className="block truncate font-medium text-ink">{p.name}</span>
                  <span className="block truncate text-xs text-subtle">{p.categoryName}</span>
                </span>
                {p.lowestPrice !== null && (
                  <span className="shrink-0 text-xs font-semibold text-navy">from {formatPrice(p.lowestPrice)}</span>
                )}
              </Link>
            </li>
          ))}
          <li>
            <button type="button" onClick={() => submit(term)} className="w-full border-t border-line px-4 py-2.5 text-left text-sm font-semibold text-navy hover:bg-surface">
              See all results for “{term.trim()}”
            </button>
          </li>
        </ul>
      )}
    </div>
  );
}
