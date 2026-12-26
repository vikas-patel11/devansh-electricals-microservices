export interface CashDay {
  openingCash: number;
  countedCash: number | null;
  note: string | null;
  version: number;
}

export interface CashMovement {
  id: number;
  direction: "IN" | "OUT";
  amount: number;
  reason: string;
  createdAt: string;
  voidedAt: string | null;
  voidReason: string | null;
}

export interface DailyCashSummary {
  date: string;
  onlineSales: number;
  counterSales: number;
  creditBilled: number;
  counterReceipts: Record<string, number>;
  accountReceipts: Record<string, number>;
  refunds: Record<string, number>;
  supplierCashPaid: number;
  unknownPaymentCount: number;
  day: CashDay | null;
  suggestedOpening: number | null;
  manualCashIn: number;
  manualCashOut: number;
  expectedCash: number | null;
  difference: number | null;
  movements: CashMovement[];
}

export interface DailyOnlinePayments {
  date: string;
  timestampZone: string;
  captured: number;
  refunded: number;
  mockCaptured: number;
  mockRefunded: number;
  missingCaptureHistory: number;
}
