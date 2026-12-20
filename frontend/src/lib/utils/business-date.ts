/**
 * Business dates for the shop's sales reports. The backend groups sales by
 * the calendar day in India (Asia/Kolkata), so the UI builds its date ranges
 * the same way, whatever the viewer's own time zone is.
 */
const isoInIndia = new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Kolkata", year: "numeric", month: "2-digit", day: "2-digit" });

/** yyyy-MM-dd for "today" in India. */
export function todayIso(): string {
  return isoInIndia.format(new Date());
}

/** Adds days to a yyyy-MM-dd date (calendar arithmetic, no time zone involved). */
export function addDays(iso: string, days: number): string {
  const [y, m, d] = iso.split("-").map(Number);
  const dt = new Date(Date.UTC(y, m - 1, d + days));
  return dt.toISOString().slice(0, 10);
}

export function startOfMonth(iso: string): string {
  return `${iso.slice(0, 7)}-01`;
}

export function endOfMonth(iso: string): string {
  const [y, m] = iso.split("-").map(Number);
  return new Date(Date.UTC(y, m, 0)).toISOString().slice(0, 10);
}

export function currentYear(): number {
  return Number(todayIso().slice(0, 4));
}

export const MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"];
export const MONTHS_LONG = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];

/** "2 Dec" / "2 Dec 2026" from yyyy-MM-dd. */
export function formatDay(iso: string, withYear = false): string {
  const [y, m, d] = iso.split("-").map(Number);
  return `${d} ${MONTHS[m - 1]}${withYear ? ` ${y}` : ""}`;
}

export type RangePreset = "today" | "yesterday" | "7d" | "30d" | "thisMonth" | "lastMonth" | "thisYear";

export const RANGE_PRESETS: { value: RangePreset; label: string }[] = [
  { value: "today", label: "Today" },
  { value: "yesterday", label: "Yesterday" },
  { value: "7d", label: "Last 7 days" },
  { value: "30d", label: "Last 30 days" },
  { value: "thisMonth", label: "This month" },
  { value: "lastMonth", label: "Last month" },
  { value: "thisYear", label: "This year" },
];

export function presetRange(p: RangePreset): { from: string; to: string } {
  const t = todayIso();
  switch (p) {
    case "today":
      return { from: t, to: t };
    case "yesterday": {
      const y = addDays(t, -1);
      return { from: y, to: y };
    }
    case "7d":
      return { from: addDays(t, -6), to: t };
    case "30d":
      return { from: addDays(t, -29), to: t };
    case "thisMonth":
      return { from: startOfMonth(t), to: t };
    case "lastMonth": {
      const lastDay = addDays(startOfMonth(t), -1);
      return { from: startOfMonth(lastDay), to: lastDay };
    }
    case "thisYear":
      return { from: `${t.slice(0, 4)}-01-01`, to: t };
  }
}
