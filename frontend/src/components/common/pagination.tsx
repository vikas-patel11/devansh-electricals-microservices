"use client";

import Link from "next/link";
import { ChevronLeft, ChevronRight } from "lucide-react";
import type { ReactNode } from "react";
import { cn } from "@/lib/utils";

function pageWindow(current: number, total: number): (number | "…")[] {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i);
  const pages = new Set([0, total - 1, current - 1, current, current + 1].filter((p) => p >= 0 && p < total));
  const sorted = [...pages].sort((a, b) => a - b);
  const out: (number | "…")[] = [];
  sorted.forEach((p, i) => {
    if (i > 0 && p - sorted[i - 1] > 1) out.push("…");
    out.push(p);
  });
  return out;
}

const item = "inline-flex h-9 min-w-9 items-center justify-center rounded-md px-3 text-sm font-medium transition-colors";

/**
 * Zero-based page index, matching Spring's Pageable.
 * - `linkBase` (serializable, usable from Server Components) → pages are links,
 *   with `page` set in the query string.
 * - `onPageChange` → pages are buttons driving client state.
 */
export function Pagination({
  page,
  totalPages,
  linkBase,
  onPageChange,
  className,
}: {
  page: number;
  totalPages: number;
  linkBase?: { pathname: string; query?: Record<string, string | undefined> };
  onPageChange?: (page: number) => void;
  className?: string;
}) {
  if (totalPages <= 1) return null;

  const hrefFor = (target: number) => {
    const params = new URLSearchParams();
    for (const [k, v] of Object.entries(linkBase?.query ?? {})) if (v) params.set(k, v);
    if (target > 0) params.set("page", String(target));
    else params.delete("page");
    const qs = params.toString();
    return `${linkBase?.pathname ?? ""}${qs ? `?${qs}` : ""}`;
  };

  const control = (target: number, children: ReactNode, opts: { active?: boolean; disabled?: boolean; label: string }) => {
    const cls = cn(
      item,
      opts.active ? "bg-navy text-white" : "text-ink hover:bg-surface",
      opts.disabled && "pointer-events-none opacity-40",
    );
    if (linkBase && !opts.disabled) {
      return (
        <Link key={opts.label} href={hrefFor(target)} className={cls} aria-label={opts.label} aria-current={opts.active ? "page" : undefined}>
          {children}
        </Link>
      );
    }
    return (
      <button
        key={opts.label}
        type="button"
        className={cls}
        disabled={opts.disabled}
        aria-label={opts.label}
        aria-current={opts.active ? "page" : undefined}
        onClick={() => onPageChange?.(target)}
      >
        {children}
      </button>
    );
  };

  return (
    <nav aria-label="Pagination" className={cn("flex items-center justify-center gap-1", className)}>
      {control(page - 1, <ChevronLeft className="size-4" />, { disabled: page === 0, label: "Previous page" })}
      {pageWindow(page, totalPages).map((p, i) =>
        p === "…" ? (
          <span key={`gap-${i}`} className="px-1 text-subtle">
            …
          </span>
        ) : (
          control(p, p + 1, { active: p === page, label: `Page ${p + 1}` })
        ),
      )}
      {control(page + 1, <ChevronRight className="size-4" />, { disabled: page >= totalPages - 1, label: "Next page" })}
    </nav>
  );
}
