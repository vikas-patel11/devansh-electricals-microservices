"use client";

import { Table2, ChartColumn } from "lucide-react";
import { useState, type CSSProperties } from "react";
import { cn } from "@/lib/utils";
import { formatPrice } from "@/lib/utils/format";

/**
 * Online vs offline, stacked per period (day or month). Categorical slots 1–2
 * of the validated reference palette: blue = online, orange = offline (orange is
 * under 3:1 on white, so a legend and a table view are always available).
 */
const SERIES_VARS = { "--series-online": "#257de0", "--series-offline": "#f47230" } as CSSProperties;

export interface ChannelPoint {
  key: string;
  /** Short axis label, e.g. "2 Dec" or "Mar". */
  label: string;
  /** Full label for tooltip/table, e.g. "2 Dec 2026" or "March". */
  fullLabel: string;
  online: number;
  offline: number;
  /** Extra tooltip/table lines, e.g. profit, purchases. */
  extra?: { label: string; value: string }[];
}

function niceMax(v: number): number {
  if (v <= 0) return 1;
  const pow = 10 ** Math.floor(Math.log10(v));
  const n = v / pow;
  const step = n <= 1 ? 1 : n <= 2 ? 2 : n <= 2.5 ? 2.5 : n <= 5 ? 5 : 10;
  return step * pow;
}

function compactInr(v: number): string {
  if (v >= 1e7) return `₹${(v / 1e7).toFixed(1).replace(/\.0$/, "")}Cr`;
  if (v >= 1e5) return `₹${(v / 1e5).toFixed(1).replace(/\.0$/, "")}L`;
  if (v >= 1e3) return `₹${(v / 1e3).toFixed(1).replace(/\.0$/, "")}k`;
  return `₹${Math.round(v)}`;
}

export function ChannelBarChart({
  points,
  title,
  description,
  valueFormat = formatPrice,
  axisFormat = compactInr,
  height = 220,
}: {
  points: ChannelPoint[];
  title: string;
  description?: string;
  valueFormat?: (v: number) => string;
  axisFormat?: (v: number) => string;
  height?: number;
}) {
  const [view, setView] = useState<"chart" | "table">("chart");
  const [hover, setHover] = useState<number | null>(null);

  // Reversals (cancellations) can make a period net-negative; the chart plots from zero up.
  const pos = (n: number) => Math.max(0, n);
  const max = niceMax(Math.max(0, ...points.map((p) => pos(p.online) + pos(p.offline))));
  const ticks = [0, 0.25, 0.5, 0.75, 1].map((t) => t * max);
  const labelEvery = Math.max(1, Math.ceil(points.length / 10));
  const totalOnline = points.reduce((s, p) => s + p.online, 0);
  const totalOffline = points.reduce((s, p) => s + p.offline, 0);

  return (
    <section className="rounded-xl border border-line bg-white p-5" style={SERIES_VARS}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-navy">{title}</h2>
          {description && <p className="mt-0.5 text-xs text-subtle">{description}</p>}
        </div>
        <div className="flex items-center gap-4">
          <ul className="flex items-center gap-4 text-xs text-ink" aria-label="Legend">
            <li className="flex items-center gap-1.5">
              <span aria-hidden className="size-2.5 rounded-sm" style={{ background: "var(--series-online)" }} />
              Online <span className="text-subtle tabular-nums">{valueFormat(totalOnline)}</span>
            </li>
            <li className="flex items-center gap-1.5">
              <span aria-hidden className="size-2.5 rounded-sm" style={{ background: "var(--series-offline)" }} />
              Shop <span className="text-subtle tabular-nums">{valueFormat(totalOffline)}</span>
            </li>
          </ul>
          <div className="flex rounded-md border border-line p-0.5" role="group" aria-label="View">
            <button type="button" onClick={() => setView("chart")} aria-pressed={view === "chart"} aria-label="Chart view"
              className={cn("rounded p-1", view === "chart" ? "bg-navy text-white" : "text-subtle hover:text-ink")}>
              <ChartColumn className="size-4" aria-hidden />
            </button>
            <button type="button" onClick={() => setView("table")} aria-pressed={view === "table"} aria-label="Table view"
              className={cn("rounded p-1", view === "table" ? "bg-navy text-white" : "text-subtle hover:text-ink")}>
              <Table2 className="size-4" aria-hidden />
            </button>
          </div>
        </div>
      </div>

      {view === "table" ? (
        <div className="mt-4 max-h-96 overflow-auto">
          <table className="w-full text-sm">
            <thead className="sticky top-0 bg-white text-left text-xs text-subtle uppercase">
              <tr>
                <th className="py-2 pr-4 font-semibold">Period</th>
                <th className="py-2 pr-4 text-right font-semibold">Online</th>
                <th className="py-2 pr-4 text-right font-semibold">Shop</th>
                <th className="py-2 pr-4 text-right font-semibold">Total</th>
                {points[0]?.extra?.map((e) => (
                  <th key={e.label} className="py-2 pr-4 text-right font-semibold">{e.label}</th>
                ))}
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {points.map((p) => (
                <tr key={p.key}>
                  <td className="py-1.5 pr-4 whitespace-nowrap">{p.fullLabel}</td>
                  <td className="py-1.5 pr-4 text-right tabular-nums">{valueFormat(p.online)}</td>
                  <td className="py-1.5 pr-4 text-right tabular-nums">{valueFormat(p.offline)}</td>
                  <td className="py-1.5 pr-4 text-right font-semibold tabular-nums">{valueFormat(p.online + p.offline)}</td>
                  {p.extra?.map((e) => (
                    <td key={e.label} className="py-1.5 pr-4 text-right tabular-nums">{e.value}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      ) : (
        <div className="mt-4 flex gap-2">
          {/* y axis */}
          <div className="relative w-12 shrink-0 text-right text-[11px] text-subtle tabular-nums" style={{ height }} aria-hidden>
            {ticks.map((t) => (
              <span key={t} className="absolute right-0" style={{ bottom: `${(t / max) * 100}%`, transform: "translateY(50%)" }}>
                {axisFormat(t)}
              </span>
            ))}
          </div>
          <div className="min-w-0 flex-1">
            <div className="relative" style={{ height }} role="img" aria-label={`${title}. Use the table view for exact values.`}>
              {ticks.map((t) => (
                <div key={t} aria-hidden className={cn("absolute inset-x-0 border-t", t === 0 ? "border-line" : "border-line/60 border-dashed")} style={{ bottom: `${(t / max) * 100}%` }} />
              ))}
              <div className="absolute inset-0 flex items-end">
                {points.map((p, i) => {
                  const on = (pos(p.online) / max) * 100;
                  const off = (pos(p.offline) / max) * 100;
                  const active = hover === i;
                  return (
                    <div
                      key={p.key}
                      className="relative flex h-full flex-1 cursor-default flex-col items-center justify-end outline-none"
                      tabIndex={0}
                      aria-label={`${p.fullLabel}: online ${valueFormat(p.online)}, shop ${valueFormat(p.offline)}`}
                      onMouseEnter={() => setHover(i)}
                      onMouseLeave={() => setHover(null)}
                      onFocus={() => setHover(i)}
                      onBlur={() => setHover(null)}
                    >
                      {active && <div aria-hidden className="absolute inset-y-0 w-full bg-navy/[0.04]" />}
                      <div className="relative flex w-[70%] max-w-6 flex-col items-stretch justify-end" style={{ height: "100%" }}>
                        {off > 0 && (
                          <div className={cn("rounded-t-[4px]")} style={{ height: `${off}%`, background: "var(--series-offline)", marginBottom: on > 0 ? 2 : 0 }} />
                        )}
                        {on > 0 && (
                          <div className={cn(off > 0 ? "" : "rounded-t-[4px]")} style={{ height: `${on}%`, background: "var(--series-online)" }} />
                        )}
                      </div>
                      {active && (
                        <div
                          role="tooltip"
                          className={cn(
                            "pointer-events-none absolute bottom-full z-10 mb-1 w-48 rounded-lg border border-line bg-white p-2.5 text-xs shadow-lg",
                            i > points.length * 0.66 ? "right-0" : i < points.length * 0.33 ? "left-0" : "left-1/2 -translate-x-1/2",
                          )}
                        >
                          <p className="font-semibold text-ink">{p.fullLabel}</p>
                          <dl className="mt-1.5 space-y-1">
                            <div className="flex justify-between gap-2">
                              <dt className="flex items-center gap-1.5 text-subtle"><span className="size-2 rounded-sm" style={{ background: "var(--series-online)" }} />Online</dt>
                              <dd className="tabular-nums text-ink">{valueFormat(p.online)}</dd>
                            </div>
                            <div className="flex justify-between gap-2">
                              <dt className="flex items-center gap-1.5 text-subtle"><span className="size-2 rounded-sm" style={{ background: "var(--series-offline)" }} />Shop</dt>
                              <dd className="tabular-nums text-ink">{valueFormat(p.offline)}</dd>
                            </div>
                            <div className="flex justify-between gap-2 border-t border-line pt-1 font-semibold">
                              <dt className="text-ink">Total</dt>
                              <dd className="tabular-nums text-ink">{valueFormat(p.online + p.offline)}</dd>
                            </div>
                            {p.extra?.map((e) => (
                              <div key={e.label} className="flex justify-between gap-2">
                                <dt className="text-subtle">{e.label}</dt>
                                <dd className="tabular-nums text-ink">{e.value}</dd>
                              </div>
                            ))}
                          </dl>
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            </div>
            {/* x axis */}
            <div className="mt-1.5 flex text-[11px] text-subtle" aria-hidden>
              {points.map((p, i) => (
                <span key={p.key} className="flex-1 truncate text-center">
                  {i % labelEvery === 0 ? p.label : ""}
                </span>
              ))}
            </div>
          </div>
        </div>
      )}
    </section>
  );
}
