import type { Tone } from "@/lib/utils/status";
import { addDays } from "@/lib/utils/business-date";
import type { DepositTxnType, DocumentType, InvoiceStatus, LeaseStatus, RentDueTiming, RentPaymentMode, UnitStatus, UnitType } from "@/types/rental";

/** Labels and badge tones for the rental admin screens. */

export const UNIT_STATUS: Record<UnitStatus, { label: string; tone: Tone }> = {
  VACANT: { label: "Vacant", tone: "warning" },
  OCCUPIED: { label: "Occupied", tone: "success" },
  NOTICE_PERIOD: { label: "Notice period", tone: "info" },
  MAINTENANCE: { label: "Maintenance", tone: "neutral" },
  OWNER_OCCUPIED: { label: "Owner use", tone: "info" },
};

export const LEASE_STATUS: Record<LeaseStatus, { label: string; tone: Tone }> = {
  DRAFT: { label: "Draft", tone: "neutral" },
  ACTIVE: { label: "Active", tone: "success" },
  NOTICE: { label: "Under notice", tone: "info" },
  RENEWED: { label: "Renewed", tone: "neutral" },
  EXPIRED: { label: "Ended", tone: "neutral" },
  TERMINATED: { label: "Terminated", tone: "warning" },
};

export const INVOICE_STATUS: Record<InvoiceStatus, { label: string; tone: Tone }> = {
  DUE: { label: "Due", tone: "info" },
  PARTIALLY_PAID: { label: "Part paid", tone: "warning" },
  OVERDUE: { label: "Overdue", tone: "danger" },
  PAID: { label: "Paid", tone: "success" },
  CANCELLED: { label: "Cancelled", tone: "neutral" },
};

export const UNIT_TYPES: { value: UnitType; label: string }[] = [
  { value: "GALA", label: "Gala" },
  { value: "SHOP", label: "Shop" },
  { value: "OFFICE", label: "Office" },
  { value: "GODOWN", label: "Godown" },
  { value: "FLAT", label: "Flat" },
  { value: "ROOM", label: "Room" },
  { value: "OTHER", label: "Other" },
];

export const unitTypeLabel = (t: UnitType) => UNIT_TYPES.find((u) => u.value === t)?.label ?? t;

/** Modes the owner can pick when recording rent. DEPOSIT_ADJUSTMENT is created from the deposit section. */
export const PAYMENT_MODES: { value: RentPaymentMode; label: string }[] = [
  { value: "CASH", label: "Cash" },
  { value: "UPI", label: "UPI" },
  { value: "BANK_TRANSFER", label: "Bank" },
  { value: "CHEQUE", label: "Cheque" },
  { value: "TDS", label: "TDS deducted" },
];

export const MODE_LABEL: Record<RentPaymentMode, string> = {
  CASH: "Cash",
  UPI: "UPI",
  BANK_TRANSFER: "Bank",
  CHEQUE: "Cheque",
  TDS: "TDS",
  DEPOSIT_ADJUSTMENT: "From deposit",
};

export const DEPOSIT_TXN: Record<DepositTxnType, { label: string; inflow: boolean }> = {
  RECEIVED: { label: "Received", inflow: true },
  TRANSFER_IN: { label: "Moved from previous lease", inflow: true },
  DEDUCTION: { label: "Deducted (damages, dues)", inflow: false },
  ADJUSTED_TO_RENT: { label: "Used for rent dues", inflow: false },
  REFUNDED: { label: "Refunded", inflow: false },
  FORFEITED: { label: "Forfeited", inflow: false },
  TRANSFER_OUT: { label: "Moved to renewal", inflow: false },
};

export const DOCUMENT_TYPES: { value: DocumentType; label: string }[] = [
  { value: "AGREEMENT", label: "Rent agreement" },
  { value: "ID_PROOF", label: "ID proof" },
  { value: "PAN", label: "PAN card" },
  { value: "GST_CERTIFICATE", label: "GST certificate" },
  { value: "POLICE_VERIFICATION", label: "Police verification" },
  { value: "SHOP_LICENSE", label: "Shop & establishment licence" },
  { value: "OTHER", label: "Other" },
];

/** "2026-12" → "Dec 2026" */
export function monthLabel(ym: string | null | undefined): string {
  if (!ym) return "—";
  const [y, m] = ym.split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, 1)).toLocaleString("en-IN", { month: "short", year: "numeric", timeZone: "UTC" });
}

/** Number input value → number, or undefined when blank. */
export function num(v: string): number | undefined {
  const t = v.trim();
  if (t === "") return undefined;
  const n = Number(t);
  return Number.isFinite(n) ? n : undefined;
}

function daysInMonth(year: number, monthNumber: number): number {
  return [31, year % 4 === 0 && (year % 100 !== 0 || year % 400 === 0) ? 29 : 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31][monthNumber - 1];
}

/** Rent is named for the calendar month containing most days; ties use the start month. */
export function rentCycleMonth(start: string, end: string): string {
  const startMonth = start.slice(0, 7);
  const endMonth = end.slice(0, 7);
  if (startMonth === endMonth) return startMonth;
  const [year, month, day] = start.split("-").map(Number);
  const startDays = daysInMonth(year, month) - day + 1;
  return Number(end.slice(8, 10)) > startDays ? endMonth : startMonth;
}

export function rentCycleBounds(month: string, leaseStart: string, leaseEnd: string): { start: string; end: string } {
  const [year, monthNumber] = month.split("-").map(Number);
  const day = Number(leaseStart.slice(8, 10));
  const start = `${month}-${String(Math.min(day, daysInMonth(year, monthNumber))).padStart(2, "0")}`;
  const next = new Date(Date.UTC(year, monthNumber, 1));
  const nextYear = next.getUTCFullYear();
  const nextMonth = next.getUTCMonth() + 1;
  const nextStart = `${nextYear}-${String(nextMonth).padStart(2, "0")}-${String(Math.min(day, daysInMonth(nextYear, nextMonth))).padStart(2, "0")}`;
  const end = addDays(nextStart, -1);
  return { start, end: leaseEnd < end ? leaseEnd : end };
}

export function canRecordCurrentCycle(startDate: string, endDate: string, today: string, timing: RentDueTiming): boolean {
  if (timing !== "CYCLE_START" || !/^\d{4}-\d{2}-\d{2}$/.test(startDate)) return false;
  const [year, month] = today.split("-").map(Number);
  const startDay = Number(startDate.slice(8, 10));
  if (startDay < 1 || startDay > 31) return false;
  const cycleStart = `${today.slice(0, 7)}-${String(Math.min(startDay, daysInMonth(year, month))).padStart(2, "0")}`;
  return startDate <= cycleStart && cycleStart <= today && cycleStart <= endDate;
}

/** Expected full-cycle rent in paise, using the rate effective at the cycle start. */
export function scheduledRentPaise(
  month: string,
  startDate: string,
  endDate: string,
  monthlyRent: string,
  schedule: { effectiveFrom: string; newRent: string }[],
): number | undefined {
  const validDate = (date: string) => {
    if (!/^\d{4}-(0[1-9]|1[0-2])-\d{2}$/.test(date)) return false;
    const [year, monthNumber, day] = date.split("-").map(Number);
    return year > 0 && day > 0 && day <= daysInMonth(year, monthNumber);
  };
  const paise = (value: string) => {
    const match = /^(\d+)(?:\.(\d{0,2}))?$/.exec(value.trim());
    if (!match) return undefined;
    const result = Number(match[1]) * 100 + Number((match[2] ?? "").padEnd(2, "0"));
    return result > 0 && result <= 999999999999 ? result : undefined;
  };

  if (!/^\d{4}-(0[1-9]|1[0-2])$/.test(month) || !validDate(startDate) || !validDate(endDate) || endDate < startDate) return undefined;
  const [year, monthNumber] = month.split("-").map(Number);
  if (year === 0) return undefined;
  const fullMonth = daysInMonth(year, monthNumber);
  const start = `${month}-${String(Math.min(Number(startDate.slice(8)), fullMonth)).padStart(2, "0")}`;
  let rate = paise(monthlyRent);
  if (start < startDate || start > endDate || rate === undefined) return undefined;

  const dates = new Set<string>();
  const steps: { date: string; rate: number }[] = [];
  for (const step of schedule) {
    const newRate = paise(step.newRent);
    if (!validDate(step.effectiveFrom) || step.effectiveFrom < startDate || step.effectiveFrom > endDate || dates.has(step.effectiveFrom) || newRate === undefined) return undefined;
    dates.add(step.effectiveFrom);
    steps.push({ date: step.effectiveFrom, rate: newRate });
  }
  steps.sort((a, b) => a.date.localeCompare(b.date));
  for (const step of steps) {
    if (step.date > start) break;
    rate = step.rate;
  }
  return rate;
}

export function historicalPaymentAmounts(
  payments: { month: string; amount: string | null }[],
  allowedMonths: string[],
  startDate: string,
  endDate: string,
  monthlyRent: string,
  schedule: { effectiveFrom: string; newRent: string }[],
): string[] {
  const amounts: string[] = [];
  for (const payment of payments) {
    if (payment.amount !== null) {
      amounts.push(payment.amount);
      continue;
    }
    let remaining = allowedMonths.includes(payment.month)
      ? scheduledRentPaise(payment.month, startDate, endDate, monthlyRent, schedule)
      : undefined;
    for (let i = 0; i < amounts.length && remaining !== undefined; i++) {
      if (payments[i].month !== payment.month) continue;
      const previous = num(amounts[i]);
      remaining = previous !== undefined && previous > 0 ? remaining - Math.round(previous * 100) : undefined;
    }
    amounts.push(remaining !== undefined && remaining > 0 ? String(remaining / 100) : "");
  }
  return amounts;
}
