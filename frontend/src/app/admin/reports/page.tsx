"use client";

import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { AdminPageHeader, RequireRole } from "@/components/admin/admin-shell";
import { DailyChart, MonthlyChart, MonthlyTopProducts, StockInsightsSection, SummaryCards, TopSellers } from "@/components/admin/shop/report-sections";
import { Field } from "@/components/common/form-controls";
import { Input } from "@/components/ui/input";
import { shopApi } from "@/lib/api/endpoints";
import { cn } from "@/lib/utils";
import { currentYear, formatDay, presetRange, RANGE_PRESETS, todayIso, type RangePreset } from "@/lib/utils/business-date";

// Rendered only once RequireRole has the session, so "today" is never read while prerendering.
export default function SalesReportsPage() {
  return (
    <RequireRole roles={["ADMIN"]}>
      <SalesReports />
    </RequireRole>
  );
}

function SalesReports() {
  const [preset, setPreset] = useState<RangePreset | "custom">("30d");
  const [range, setRange] = useState(presetRange("30d"));
  const [year, setYear] = useState(currentYear());
  const { from, to } = range;

  const summary = useQuery({ queryKey: ["admin", "shop", "report", "summary", from, to], queryFn: () => shopApi.summary({ from, to }) });
  const today = useQuery({ queryKey: ["admin", "shop", "report", "summary", "today", todayIso()], queryFn: () => shopApi.summary({ from: todayIso(), to: todayIso() }) });
  const accounts = useQuery({ queryKey: ["admin", "shop", "accounts-summary"], queryFn: shopApi.accountsSummary });

  const choose = (p: RangePreset) => {
    setPreset(p);
    setRange(presetRange(p));
  };

  return (
    <>
      <AdminPageHeader
        title="Sales reports"
        description="Online and shop sales together: daily, monthly, by product and model, with profit and what to restock."
        crumbs={[{ href: "/admin/reports", label: "Sales reports" }]}
      />

      {/* Today at a glance, regardless of the selected range */}
      <section className="mb-6 flex flex-wrap items-center gap-x-6 gap-y-2 rounded-xl bg-navy px-5 py-4 text-white" aria-label="Today">
        <p className="text-xs font-bold tracking-[0.14em] text-white/60 uppercase">Today · {formatDay(todayIso(), true)}</p>
        <p className="text-sm">
          Sales <span className="ml-1 font-heading text-xl font-extrabold tabular-nums">{today.data ? `₹${today.data.combined.revenue.toLocaleString("en-IN")}` : "…"}</span>
        </p>
        <p className="text-sm text-white/80">Online <span className="font-semibold text-white tabular-nums">{today.data ? `₹${today.data.online.revenue.toLocaleString("en-IN")}` : "…"}</span></p>
        <p className="text-sm text-white/80">Shop <span className="font-semibold text-white tabular-nums">{today.data ? `₹${today.data.offline.revenue.toLocaleString("en-IN")}` : "…"}</span></p>
        <p className="text-sm text-white/80">Units <span className="font-semibold text-white tabular-nums">{today.data?.combined.units ?? "…"}</span></p>
        <p className="text-sm text-white/80">Bought <span className="font-semibold text-white tabular-nums">{today.data ? `₹${today.data.purchaseAmount.toLocaleString("en-IN")}` : "…"}</span></p>
        <span className="hidden h-6 w-px bg-white/20 sm:block" aria-hidden />
        <Link href="/admin/khata" className="text-sm text-white/80 hover:text-white">
          Udhaar to collect <span className="font-semibold text-orange tabular-nums">{accounts.data ? `₹${accounts.data.receivable.toLocaleString("en-IN")}` : "…"}</span>
        </Link>
        <Link href="/admin/suppliers" className="text-sm text-white/80 hover:text-white">
          To pay suppliers <span className="font-semibold text-white tabular-nums">{accounts.data ? `₹${accounts.data.payable.toLocaleString("en-IN")}` : "…"}</span>
        </Link>
      </section>

      {/* Filters: one row above everything they affect */}
      <div className="sticky top-0 z-10 -mx-1 mb-4 flex flex-wrap items-end gap-3 rounded-xl border border-line bg-white/95 px-4 py-3 backdrop-blur">
        <div className="flex flex-wrap gap-1.5" role="group" aria-label="Period">
          {RANGE_PRESETS.map((p) => (
            <button key={p.value} type="button" aria-pressed={preset === p.value} onClick={() => choose(p.value)}
              className={cn("h-8 rounded-full border px-3 text-xs font-semibold", preset === p.value ? "border-navy bg-navy text-white" : "border-line bg-white text-ink hover:border-navy/30")}>
              {p.label}
            </button>
          ))}
        </div>
        <div className="ml-auto flex gap-2">
          <Field id="rf" label="From">
            <Input id="rf" type="date" value={from} max={to} onChange={(e) => { if (e.target.value) { setPreset("custom"); setRange({ from: e.target.value, to }); } }} className="h-8" />
          </Field>
          <Field id="rt" label="To">
            <Input id="rt" type="date" value={to} min={from} max={todayIso()} onChange={(e) => { if (e.target.value) { setPreset("custom"); setRange({ from, to: e.target.value }); } }} className="h-8" />
          </Field>
        </div>
      </div>

      <div className="space-y-6">
        <SummaryCards data={summary.data} loading={summary.isLoading} />
        <DailyChart from={from} to={to} />
        <TopSellers from={from} to={to} year={year} />

        <div className="flex items-center justify-between border-t border-line pt-6">
          <h2 className="text-lg font-extrabold text-navy">Year view</h2>
          <div className="flex items-center gap-2 text-sm">
            <button type="button" className="rounded border border-line bg-white px-2 py-0.5 hover:bg-surface" onClick={() => setYear((y) => y - 1)} aria-label="Previous year">‹</button>
            <span className="font-semibold tabular-nums">{year}</span>
            <button type="button" className="rounded border border-line bg-white px-2 py-0.5 hover:bg-surface disabled:opacity-40" disabled={year >= currentYear()} onClick={() => setYear((y) => y + 1)} aria-label="Next year">›</button>
          </div>
        </div>
        <MonthlyChart year={year} />
        <MonthlyTopProducts year={year} />

        <div className="border-t border-line pt-6">
          <StockInsightsSection />
        </div>
      </div>
    </>
  );
}
