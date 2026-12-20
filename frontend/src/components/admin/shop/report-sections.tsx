"use client";

import { useQuery } from "@tanstack/react-query";
import { AlertTriangle, ArrowDownRight, PackageSearch, TrendingUp } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { AdminTable, TableMessage, Td } from "@/components/admin/table";
import { StatusBadge } from "@/components/common/status-badge";
import { Dialog, DialogContent, DialogDescription, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Skeleton } from "@/components/ui/skeleton";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { formatDay, MONTHS, MONTHS_LONG } from "@/lib/utils/business-date";
import { formatPrice } from "@/lib/utils/format";
import type { RankingGroup, RankingRow, RankingSort, SalesChannel, SalesSummary } from "@/types/api";
import { ChannelBarChart } from "./channel-bar-chart";

const num = (n: number | null | undefined) => (n == null ? "—" : n.toLocaleString("en-IN"));

// ─────────────────────────────────────────────────────────── summary cards

function Card({ label, value, sub, loading, tone }: { label: string; value: string; sub?: React.ReactNode; loading: boolean; tone?: "navy" | "green" | "red" }) {
  return (
    <div className="rounded-xl border border-line bg-white p-4">
      <p className="text-xs font-medium text-subtle">{label}</p>
      {loading ? (
        <Skeleton className="mt-2 h-7 w-24" />
      ) : (
        <p className={cn("mt-1 font-heading text-2xl font-extrabold tabular-nums", tone === "green" ? "text-green-700" : tone === "red" ? "text-error" : "text-navy")}>{value}</p>
      )}
      {sub && !loading && <p className="mt-1 text-xs text-subtle">{sub}</p>}
    </div>
  );
}

export function SummaryCards({ data, loading }: { data?: SalesSummary; loading: boolean }) {
  const c = data?.combined;
  const profitTone = c && c.profit < 0 ? "red" : "green";
  return (
    <section className="grid grid-cols-2 gap-3 md:grid-cols-4" aria-label="Totals for the selected period">
      <Card label="Total sales" value={formatPrice(c?.revenue)} loading={loading} sub={c ? `${num(c.units)} units · ${num(c.tickets)} orders & bills` : undefined} />
      <Card label="Online" value={formatPrice(data?.online.revenue)} loading={loading} sub={data ? `${num(data.online.units)} units · ${num(data.online.tickets)} orders` : undefined} />
      <Card label="Shop (counter)" value={formatPrice(data?.offline.revenue)} loading={loading} sub={data ? `${num(data.offline.units)} units · ${num(data.offline.tickets)} bills` : undefined} />
      <Card
        label="Profit (before GST)"
        value={formatPrice(c?.profit)}
        tone={profitTone}
        loading={loading}
        sub={c ? (c.costCoveragePct < 100 && c.revenue !== 0 ? <span className="text-amber-700">Cost known for {c.costCoveragePct}% of sales — record purchases for the rest</span> : `GST collected ${formatPrice(c.gst)}`) : undefined}
      />
      <Card label="Purchases" value={formatPrice(data?.purchaseAmount)} loading={loading} sub={data ? `${num(data.purchasedUnits)} units · ${num(data.purchaseCount)} supplier bills` : undefined} />
      <Card label="Avg. bill / order" value={c && c.tickets > 0 ? formatPrice(c.revenue / c.tickets) : "—"} loading={loading} />
      <Card label="Online share" value={c && c.revenue > 0 ? `${Math.round(((data?.online.revenue ?? 0) / c.revenue) * 100)}%` : "—"} loading={loading} />
      <Card label="Taxable value" value={formatPrice(c?.taxable)} loading={loading} sub={c ? `+ GST ${formatPrice(c.gst)}` : undefined} />
    </section>
  );
}

// ─────────────────────────────────────────────────────────── daily & monthly charts

export function DailyChart({ from, to }: { from: string; to: string }) {
  const q = useQuery({ queryKey: ["admin", "shop", "report", "daily", from, to], queryFn: () => shopApi.daily({ from, to }) });
  if (q.isLoading) return <Skeleton className="h-72 rounded-xl" />;
  if (q.isError || !q.data) return <p className="rounded-xl border border-line bg-white p-5 text-sm text-subtle">Daily sales couldn&apos;t be loaded (the daily view covers at most 400 days).</p>;
  return (
    <ChannelBarChart
      title="Daily sales"
      description={`${formatDay(from, true)} – ${formatDay(to, true)} · amounts include GST`}
      points={q.data.map((r) => ({
        key: r.date as string,
        label: formatDay(r.date as string),
        fullLabel: formatDay(r.date as string, true),
        online: r.onlineRevenue,
        offline: r.offlineRevenue,
        extra: [
          { label: "Units", value: num(r.units) },
          { label: "Profit", value: formatPrice(r.profit) },
          { label: "Purchases", value: formatPrice(r.purchaseAmount) },
        ],
      }))}
    />
  );
}

export function MonthlyChart({ year }: { year: number }) {
  const q = useQuery({ queryKey: ["admin", "shop", "report", "monthly", year], queryFn: () => shopApi.monthly(year) });
  if (q.isLoading) return <Skeleton className="h-72 rounded-xl" />;
  if (q.isError || !q.data) return <p className="rounded-xl border border-line bg-white p-5 text-sm text-subtle">Monthly sales couldn&apos;t be loaded.</p>;
  return (
    <ChannelBarChart
      title={`Month by month — ${year}`}
      description="Compare months at a glance; switch to the table for exact figures."
      points={q.data.map((r) => ({
        key: String(r.month),
        label: MONTHS[(r.month ?? 1) - 1],
        fullLabel: `${MONTHS_LONG[(r.month ?? 1) - 1]} ${year}`,
        online: r.onlineRevenue,
        offline: r.offlineRevenue,
        extra: [
          { label: "Units", value: num(r.units) },
          { label: "Profit", value: formatPrice(r.profit) },
          { label: "Purchases", value: formatPrice(r.purchaseAmount) },
        ],
      }))}
    />
  );
}

// ─────────────────────────────────────────────────────────── rankings

const GROUPS: { value: RankingGroup; label: string }[] = [
  { value: "PRODUCT", label: "Products" },
  { value: "VARIANT", label: "Models" },
  { value: "BRAND", label: "Brands" },
  { value: "CATEGORY", label: "Categories" },
];
const SORTS: { value: RankingSort; label: string }[] = [
  { value: "UNITS", label: "Units sold" },
  { value: "REVENUE", label: "Sales value" },
  { value: "PROFIT", label: "Profit" },
];

function Pills<T extends string>({ value, options, onChange, label }: { value: T; options: { value: T; label: string }[]; onChange: (v: T) => void; label: string }) {
  return (
    <div className="flex flex-wrap gap-1.5" role="group" aria-label={label}>
      {options.map((o) => (
        <button key={o.value} type="button" aria-pressed={value === o.value} onClick={() => onChange(o.value)}
          className={cn("h-8 rounded-full border px-3 text-xs font-semibold", value === o.value ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}>
          {o.label}
        </button>
      ))}
    </div>
  );
}

export function TopSellers({ from, to, year }: { from: string; to: string; year: number }) {
  const [groupBy, setGroupBy] = useState<RankingGroup>("PRODUCT");
  const [sortBy, setSortBy] = useState<RankingSort>("UNITS");
  const [channel, setChannel] = useState<"ALL" | SalesChannel>("ALL");
  const [trendFor, setTrendFor] = useState<RankingRow | null>(null);
  const q = useQuery({
    queryKey: ["admin", "shop", "report", "ranking", from, to, groupBy, sortBy, channel],
    queryFn: () => shopApi.ranking({ from, to, groupBy, sortBy, channel, limit: 50 }),
  });
  const isModel = groupBy === "VARIANT";
  const head = ["#", groupBy === "VARIANT" ? "Model" : groupBy === "PRODUCT" ? "Product" : groupBy === "BRAND" ? "Brand" : "Category", "Units", "Online / Shop", "Sales value", "Share", "Profit", "Margin"];
  if (isModel) head.push("In stock", "Sells / day", "Stock lasts");

  return (
    <section className="rounded-xl border border-line bg-white p-5">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="flex items-center gap-2 text-base font-bold text-navy"><TrendingUp className="size-4" aria-hidden /> Top sellers</h2>
          <p className="mt-0.5 text-xs text-subtle">Best first, for the selected period. {groupBy === "PRODUCT" && "Click a product to see its months and models."}</p>
        </div>
        <div className="flex flex-wrap gap-3">
          <Pills label="Group by" value={groupBy} options={GROUPS} onChange={setGroupBy} />
          <Pills label="Sort by" value={sortBy} options={SORTS} onChange={setSortBy} />
          <Pills label="Channel" value={channel} options={[{ value: "ALL", label: "All" }, { value: "ONLINE", label: "Online" }, { value: "OFFLINE", label: "Shop" }]} onChange={setChannel} />
        </div>
      </div>
      <div className="mt-4">
        <AdminTable head={head} minWidth={isModel ? "72rem" : "56rem"}>
          {q.isLoading ? (
            <TableMessage colSpan={head.length}>Loading…</TableMessage>
          ) : q.isError ? (
            <TableMessage colSpan={head.length}>Couldn&apos;t load the ranking.</TableMessage>
          ) : !q.data?.length ? (
            <TableMessage colSpan={head.length}>No sales in this period.</TableMessage>
          ) : (
            q.data.map((r, i) => (
              <tr key={r.key} className="hover:bg-surface/60">
                <Td className="w-10 text-subtle tabular-nums">{i + 1}</Td>
                <Td>
                  {groupBy === "PRODUCT" && r.productId != null ? (
                    <button type="button" className="text-left font-medium text-navy hover:underline" onClick={() => setTrendFor(r)}>{r.name}</button>
                  ) : (
                    <p className="font-medium">{r.name}</p>
                  )}
                  {isModel && <p className="text-xs text-subtle">{[r.variantLabel, r.brandName, r.sku].filter(Boolean).join(" · ")}</p>}
                </Td>
                <Td className="font-semibold tabular-nums">{num(r.units)}</Td>
                <Td className="whitespace-nowrap text-subtle tabular-nums">{num(r.onlineUnits)} / {num(r.offlineUnits)}</Td>
                <Td className="tabular-nums">{formatPrice(r.revenue)}</Td>
                <Td className="w-32">
                  <div className="flex items-center gap-2">
                    <div className="h-1.5 flex-1 rounded-full bg-surface" aria-hidden>
                      <div className="h-full rounded-full bg-navy" style={{ width: `${Math.max(0, Math.min(100, r.revenueSharePct ?? 0))}%` }} />
                    </div>
                    <span className="w-10 text-right text-xs tabular-nums">{r.revenueSharePct ?? 0}%</span>
                  </div>
                </Td>
                <Td className={cn("tabular-nums", r.profit != null && r.profit < 0 && "text-error")}>{r.profit == null ? <span className="text-subtle" title="No purchase cost recorded">—</span> : formatPrice(r.profit)}</Td>
                <Td className="tabular-nums text-subtle">{r.marginPct == null ? "—" : `${r.marginPct}%`}</Td>
                {isModel && (
                  <>
                    <Td className="tabular-nums">{num(r.availableQuantity)}</Td>
                    <Td className="tabular-nums">{r.avgDailyUnits ?? "—"}</Td>
                    <Td className="whitespace-nowrap">
                      {r.daysOfCover == null ? "—" : r.daysOfCover < 7 ? <StatusBadge label={`${r.daysOfCover} days`} tone="danger" /> : r.daysOfCover < 15 ? <StatusBadge label={`${r.daysOfCover} days`} tone="warning" /> : `${r.daysOfCover} days`}
                    </Td>
                  </>
                )}
              </tr>
            ))
          )}
        </AdminTable>
      </div>
      {trendFor?.productId != null && <ProductTrendDialog productId={trendFor.productId} name={trendFor.name} initialYear={year} onClose={() => setTrendFor(null)} />}
    </section>
  );
}

// ─────────────────────────────────────────────────────────── product trend

function ProductTrendDialog({ productId, name, initialYear, onClose }: { productId: number; name: string; initialYear: number; onClose: () => void }) {
  const [year, setYear] = useState(initialYear);
  const q = useQuery({ queryKey: ["admin", "shop", "report", "trend", productId, year], queryFn: () => shopApi.productTrend(productId, year) });
  const t = q.data;
  const max = Math.max(1, ...(t?.months.map((m) => m.units) ?? [1]));
  return (
    <Dialog open onOpenChange={(o) => !o && onClose()}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-3xl">
        <DialogHeader>
          <DialogTitle className="font-heading text-navy">{t?.productName ?? name}</DialogTitle>
          <DialogDescription>Units sold each month, online and in the shop, and which models sell most.</DialogDescription>
        </DialogHeader>
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-2 text-sm">
            <button type="button" className="rounded border border-line px-2 py-0.5 hover:bg-surface" onClick={() => setYear((y) => y - 1)} aria-label="Previous year">‹</button>
            <span className="font-semibold tabular-nums">{year}</span>
            <button type="button" className="rounded border border-line px-2 py-0.5 hover:bg-surface" onClick={() => setYear((y) => y + 1)} aria-label="Next year">›</button>
          </div>
          {t && (
            <p className="text-sm text-subtle">
              {num(t.totalUnits)} units · {formatPrice(t.totalRevenue)}
              {t.bestMonth && <> · best <strong className="text-ink">{MONTHS_LONG[t.bestMonth - 1]}</strong></>}
              {t.worstMonth && t.worstMonth !== t.bestMonth && <> · slowest <strong className="text-ink">{MONTHS_LONG[t.worstMonth - 1]}</strong></>}
            </p>
          )}
        </div>
        {q.isLoading ? (
          <Skeleton className="h-48" />
        ) : !t ? (
          <p className="text-sm text-subtle">Couldn&apos;t load this product.</p>
        ) : (
          <>
            {/* Single series (units per month): the heading names it, so no legend box. */}
            <div className="rounded-lg border border-line p-4">
              <p className="mb-2 text-xs font-semibold text-subtle">Units sold per month</p>
              <div className="flex h-40 items-end gap-1.5">
                {t.months.map((m) => (
                  <div key={m.month} className="group relative flex h-full flex-1 flex-col items-center justify-end outline-none" tabIndex={0}
                    aria-label={`${MONTHS_LONG[m.month - 1]}: ${m.units} units (${m.onlineUnits} online, ${m.offlineUnits} shop), ${formatPrice(m.revenue)}`}>
                    <span className="mb-1 text-[10px] text-subtle tabular-nums">{m.units > 0 ? m.units : ""}</span>
                    <div className={cn("w-[70%] max-w-6 rounded-t-[4px]", m.month === t.bestMonth ? "bg-orange" : "bg-navy")} style={{ height: `${(Math.max(0, m.units) / max) * 85}%`, minHeight: m.units > 0 ? 2 : 0 }} />
                    <div role="tooltip" className="pointer-events-none absolute bottom-full z-10 mb-1 hidden w-40 rounded-lg border border-line bg-white p-2 text-xs shadow-lg group-hover:block group-focus:block">
                      <p className="font-semibold">{MONTHS_LONG[m.month - 1]}</p>
                      <p>{m.units} units · {formatPrice(m.revenue)}</p>
                      <p className="text-subtle">{m.onlineUnits} online · {m.offlineUnits} shop</p>
                    </div>
                  </div>
                ))}
              </div>
              <div className="mt-1 flex text-[11px] text-subtle" aria-hidden>
                {t.months.map((m) => <span key={m.month} className="flex-1 text-center">{MONTHS[m.month - 1]}</span>)}
              </div>
              {t.bestMonth && <p className="mt-2 text-xs text-subtle"><span className="mr-1 inline-block size-2 rounded-sm bg-orange align-middle" /> Best month</p>}
            </div>
            <h3 className="text-sm font-bold text-navy">Models of this product ({year})</h3>
            <AdminTable head={["Model", "Brand", "SKU", "Units", "Sales value"]} minWidth="34rem">
              {t.models.length === 0 ? (
                <TableMessage colSpan={5}>No sales this year.</TableMessage>
              ) : (
                t.models.map((m) => (
                  <tr key={m.variantId}>
                    <Td className="font-medium">{m.variantLabel ?? "—"}</Td>
                    <Td>{m.brandName ?? "—"}</Td>
                    <Td className="font-mono text-xs">{m.sku}</Td>
                    <Td className="font-semibold tabular-nums">{num(m.units)}</Td>
                    <Td className="tabular-nums">{formatPrice(m.revenue)}</Td>
                  </tr>
                ))
              )}
            </AdminTable>
          </>
        )}
      </DialogContent>
    </Dialog>
  );
}

// ─────────────────────────────────────────────────────────── seasonality

export function MonthlyTopProducts({ year }: { year: number }) {
  const q = useQuery({ queryKey: ["admin", "shop", "report", "monthly-top", year], queryFn: () => shopApi.monthlyTop(year, 3) });
  return (
    <section className="rounded-xl border border-line bg-white p-5">
      <h2 className="text-base font-bold text-navy">What sells in which month — {year}</h2>
      <p className="mt-0.5 text-xs text-subtle">Top 3 products by units each month. Use it to stock up before the busy months.</p>
      {q.isLoading ? (
        <Skeleton className="mt-4 h-40" />
      ) : (
        <ol className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {(q.data ?? []).map((m) => (
            <li key={m.month} className="rounded-lg border border-line p-3">
              <p className="text-xs font-bold tracking-wider text-subtle uppercase">{MONTHS_LONG[m.month - 1]}</p>
              {m.products.length === 0 ? (
                <p className="mt-2 text-xs text-subtle">No sales</p>
              ) : (
                <ol className="mt-2 space-y-1 text-sm">
                  {m.products.map((p, i) => (
                    <li key={`${p.productId}-${i}`} className="flex justify-between gap-2">
                      <span className="truncate"><span className="mr-1 text-subtle tabular-nums">{i + 1}.</span>{p.productName ?? `Product #${p.productId}`}</span>
                      <span className="shrink-0 font-semibold tabular-nums">{num(p.units)}</span>
                    </li>
                  ))}
                </ol>
              )}
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

// ─────────────────────────────────────────────────────────── stock insights

export function StockInsightsSection() {
  const [windowDays, setWindowDays] = useState("30");
  const q = useQuery({ queryKey: ["admin", "shop", "report", "insights", windowDays], queryFn: () => shopApi.stockInsights(Number(windowDays), 15) });
  const d = q.data;
  const title = (i: { productName: string | null; variantLabel: string | null; sku: string }) => [i.productName, i.variantLabel].filter(Boolean).join(" · ") || i.sku;
  return (
    <section className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <h2 className="text-base font-bold text-navy">What to stock more of — and less of</h2>
          <p className="mt-0.5 text-xs text-subtle">Based on online + shop sales in the last {windowDays} days.</p>
        </div>
        <Pills label="Look back" value={windowDays} options={[{ value: "30", label: "30 days" }, { value: "60", label: "60 days" }, { value: "90", label: "90 days" }]} onChange={setWindowDays} />
      </div>
      <div className="grid gap-4 xl:grid-cols-2">
        <div className="rounded-xl border border-line bg-white p-5">
          <h3 className="flex items-center gap-2 text-sm font-bold text-navy"><AlertTriangle className="size-4 text-amber-600" aria-hidden /> Reorder soon</h3>
          <p className="mt-0.5 text-xs text-subtle">Selling, and will run out within 15 days. Suggested quantity covers the next 15 days.</p>
          <div className="mt-3">
            <AdminTable head={["Model", "In stock", "Sells / day", "Lasts", "Order"]} minWidth="30rem">
              {q.isLoading ? <TableMessage colSpan={5}>Loading…</TableMessage> : !d?.reorder.length ? <TableMessage colSpan={5}>Nothing is about to run out.</TableMessage> : d.reorder.map((r) => (
                <tr key={r.variantId}>
                  <Td><p className="font-medium">{title(r)}</p><p className="text-xs text-subtle">{[r.brandName, r.sku].filter(Boolean).join(" · ")}</p></Td>
                  <Td className={cn("tabular-nums", r.availableQuantity <= 0 && "font-semibold text-error")}>{r.availableQuantity}</Td>
                  <Td className="tabular-nums">{r.avgDailyUnits}</Td>
                  <Td className="whitespace-nowrap">{r.daysOfCover == null ? "—" : r.daysOfCover < 7 ? <StatusBadge label={`${r.daysOfCover} d`} tone="danger" /> : <StatusBadge label={`${r.daysOfCover} d`} tone="warning" />}</Td>
                  <Td className="font-semibold tabular-nums">+{r.suggestedOrderQty}</Td>
                </tr>
              ))}
            </AdminTable>
          </div>
        </div>
        <div className="rounded-xl border border-line bg-white p-5">
          <h3 className="flex items-center gap-2 text-sm font-bold text-navy"><ArrowDownRight className="size-4 text-subtle" aria-hidden /> Not selling</h3>
          <p className="mt-0.5 text-xs text-subtle">
            In stock but no sale in {windowDays} days{d && d.slowMoverStockValue > 0 ? <> · <strong className="text-ink">{formatPrice(d.slowMoverStockValue)}</strong> tied up</> : null}. Consider buying less, or a discount.
          </p>
          <div className="mt-3">
            <AdminTable head={["Model", "In stock", "Last sold", "Stock value"]} minWidth="28rem">
              {q.isLoading ? <TableMessage colSpan={4}>Loading…</TableMessage> : !d?.slowMovers.length ? <TableMessage colSpan={4}>Everything in stock has sold recently.</TableMessage> : d.slowMovers.map((r) => (
                <tr key={r.variantId}>
                  <Td><p className="font-medium">{title(r)}</p><p className="text-xs text-subtle">{[r.brandName, r.sku].filter(Boolean).join(" · ")}</p></Td>
                  <Td className="tabular-nums">{r.availableQuantity}</Td>
                  <Td className="whitespace-nowrap text-subtle">{r.lastSoldOn ? formatDay(r.lastSoldOn, true) : "Never"}</Td>
                  <Td className="tabular-nums">{r.stockValue == null ? "—" : formatPrice(r.stockValue)}</Td>
                </tr>
              ))}
            </AdminTable>
          </div>
        </div>
      </div>
      <p className="flex items-center gap-1.5 text-xs text-subtle">
        <PackageSearch className="size-3.5" aria-hidden /> Record supplier deliveries on the <Link href="/admin/purchases" className="text-navy hover:underline">Purchases</Link> page so stock value and profit are accurate.
      </p>
    </section>
  );
}
