/** Rental Service (gala/shop rentals) — mirrors com.devanshelectricals.rental.dto. Dates are yyyy-MM-dd. */

export type PropertyCategory = "COMMERCIAL" | "RESIDENTIAL";
export type UnitType = "SHOP" | "GALA" | "OFFICE" | "GODOWN" | "FLAT" | "ROOM" | "OTHER";
export type UnitStatus = "VACANT" | "OCCUPIED" | "NOTICE_PERIOD" | "MAINTENANCE" | "OWNER_OCCUPIED";
export type LeaseStatus = "DRAFT" | "ACTIVE" | "NOTICE" | "RENEWED" | "EXPIRED" | "TERMINATED";
export type InvoiceStatus = "DUE" | "PARTIALLY_PAID" | "OVERDUE" | "PAID" | "CANCELLED";
export type InvoiceType = "RENT" | "CHARGE";
export type RentPaymentMode = "CASH" | "UPI" | "BANK_TRANSFER" | "CHEQUE" | "TDS" | "DEPOSIT_ADJUSTMENT";
export type DepositTxnType = "RECEIVED" | "TRANSFER_IN" | "DEDUCTION" | "ADJUSTED_TO_RENT" | "REFUNDED" | "FORFEITED" | "TRANSFER_OUT";
export type LateFeeType = "NONE" | "FLAT" | "PERCENT";
export type RentDueTiming = "CYCLE_START" | "CYCLE_END";
export type DocumentType = "AGREEMENT" | "ID_PROOF" | "PAN" | "GST_CERTIFICATE" | "POLICE_VERIFICATION" | "SHOP_LICENSE" | "OTHER";

export interface RentalProperty {
  id: number;
  name: string;
  category: PropertyCategory;
  addressLine1: string | null;
  addressLine2: string | null;
  city: string | null;
  state: string | null;
  pincode: string | null;
  notes: string | null;
  active: boolean;
  unitCount: number;
  occupiedCount: number;
}

export interface PropertyInput {
  name: string;
  category: PropertyCategory;
  addressLine1?: string;
  addressLine2?: string;
  city?: string;
  state?: string;
  pincode?: string;
  notes?: string;
  active?: boolean;
}

export interface LeaseBrief {
  id: number;
  leaseNumber: string;
  status: LeaseStatus;
  tenantId: number;
  tenantName: string;
  monthlyRent: number;
  startDate: string;
  endDate: string;
}

export interface RentalUnit {
  id: number;
  propertyId: number;
  propertyName: string;
  unitNumber: string;
  unitType: UnitType;
  floor: string | null;
  areaSqFt: number | null;
  expectedRent: number | null;
  status: UnitStatus;
  notes: string | null;
  active: boolean;
  currentLease: LeaseBrief | null;
}

export interface ElectricityHistoryItem {
  accountNumber: string;
  previousName: string | null;
  newName: string | null;
  changedOn: string | null;
  provider: string | null;
  entryId: string | null;
  bills: ElectricityBill[];
}

export interface ElectricityBill {
  id: string;
  fileName: string;
  contentType: string;
  size: number;
}

export interface ElectricityHistoryInput {
  accountNumber: string;
  previousName: string | null;
  newName: string | null;
  changedOn: string | null;
  provider: string | null;
  entryId: string;
  bills: ({ id: string } | { fileName: string; contentType: string; data: string })[];
}

export interface ElectricityHistory {
  version: number;
  entries: ElectricityHistoryItem[];
  billUploads?: boolean;
}

export interface UnitInput {
  propertyId: number;
  unitNumber: string;
  unitType: UnitType;
  floor?: string;
  areaSqFt?: number | null;
  expectedRent?: number | null;
  notes?: string;
  active?: boolean;
  ownerOccupied?: boolean;
}

export interface Tenant {
  id: number;
  name: string;
  contactPerson: string | null;
  phone: string | null;
  alternatePhone: string | null;
  email: string | null;
  pan: string | null;
  gstin: string | null;
  address: string | null;
  notes: string | null;
  active: boolean;
  runningLeases: number;
  outstanding: number;
  createdAt: string;
}

export interface TenantInput {
  name: string;
  contactPerson?: string;
  phone?: string;
  alternatePhone?: string;
  email?: string;
  pan?: string;
  gstin?: string;
  address?: string;
  notes?: string;
  active?: boolean;
}

export interface TenantDocument {
  id: number;
  tenantId: number;
  type: DocumentType;
  title: string;
  documentNumber: string | null;
  link: string | null;
  expiryDate: string | null;
  expired: boolean;
  verified: boolean;
  notes: string | null;
  createdAt: string;
}

export interface TenantDocumentInput {
  type: DocumentType;
  title: string;
  documentNumber?: string;
  link?: string;
  expiryDate?: string | null;
  verified: boolean;
  notes?: string;
}

export interface Lease {
  id: number;
  leaseNumber: string;
  status: LeaseStatus;
  unitId: number;
  unitNumber: string;
  unitType: UnitType;
  propertyId: number;
  propertyName: string;
  tenantId: number;
  tenantName: string;
  tenantPhone: string | null;
  tenantEmail: string | null;
  startDate: string;
  endDate: string;
  monthlyRent: number;
  securityDeposit: number;
  /** Legacy field; rentDueTiming controls new invoices. */
  rentDueDay: number;
  rentDueTiming: RentDueTiming;
  graceDays: number;
  lateFeeType: LateFeeType;
  lateFeeValue: number;
  escalationPercent: number;
  escalationAmount: number;
  escalationIntervalMonths: number;
  nextEscalationDate: string | null;
  gstApplicable: boolean;
  gstRatePercent: number;
  lockInMonths: number;
  noticePeriodDays: number;
  noticeGivenOn: string | null;
  vacateOn: string | null;
  closedOn: string | null;
  closeReason: string | null;
  renewedFromLeaseId: number | null;
  renewedToLeaseId: number | null;
  remindersEnabled: boolean;
  notes: string | null;
  outstanding: number;
  overdue: number;
  advance: number;
  depositHeld: number;
  daysToExpiry: number | null;
  createdAt: string;
}

export interface LeaseInput {
  unitId: number;
  tenantId: number;
  startDate: string;
  endDate: string;
  monthlyRent: number;
  securityDeposit?: number;
  /** Legacy field retained for API compatibility. */
  rentDueDay?: number;
  rentDueTiming?: RentDueTiming;
  graceDays?: number;
  lateFeeType?: LateFeeType;
  lateFeeValue?: number;
  escalationPercent?: number;
  escalationAmount?: number;
  escalationIntervalMonths?: number;
  gstApplicable?: boolean;
  gstRatePercent?: number;
  lockInMonths?: number;
  noticePeriodDays?: number;
  remindersEnabled?: boolean;
  notes?: string;
  activate?: boolean;
  depositReceived?: number;
  depositReceivedOn?: string;
  depositMode?: RentPaymentMode;
  openingBalance?: number;
  rentSchedule?: RentStepInput[];
  paidThrough?: string;
  paidOn?: string;
  paidMode?: RentPaymentMode;
  historicalPayments?: HistoricalRentPaymentInput[];
}

export interface HistoricalRentPaymentInput {
  month: string;
  amount: number;
  receivedOn: string;
  mode: RentPaymentMode;
}

export interface RentStepInput {
  id?: number;
  effectiveFrom: string;
  newRent: number;
  reason?: string;
}

export interface RentChange {
  id: number;
  effectiveFrom: string;
  oldRent: number | null;
  newRent: number;
  reason: string | null;
  applied: boolean;
  appliedAt: string | null;
}

export interface DepositTxn {
  id: number;
  type: DepositTxnType;
  amount: number;
  txnDate: string | null;
  mode: RentPaymentMode | null;
  reference: string | null;
  note: string | null;
  paymentId: number | null;
  createdAt: string;
}

export interface DepositSummary {
  leaseId: number;
  agreed: number;
  held: number;
  received: number;
  pendingToCollect: number;
  refunded: number;
  deducted: number;
  adjustedToRent: number;
  transactions: DepositTxn[];
}

export interface AllocationLine {
  paymentId: number;
  receiptNumber: string;
  invoiceId: number;
  invoiceNumber: string;
  description: string;
  receivedOn: string;
  mode: RentPaymentMode;
  amount: number;
}

export interface RentInvoice {
  id: number;
  invoiceNumber: string;
  type: InvoiceType;
  status: InvoiceStatus;
  leaseId: number;
  leaseNumber: string;
  tenantId: number;
  tenantName: string;
  unitId: number;
  unitNumber: string;
  propertyName: string;
  periodMonth: string | null;
  periodStart: string | null;
  periodEnd: string | null;
  description: string;
  issueDate: string;
  dueDate: string;
  baseAmount: number;
  gstAmount: number;
  lateFee: number;
  waivedAmount: number;
  totalAmount: number;
  paidAmount: number;
  balance: number;
  daysOverdue: number;
  notes: string | null;
  payments: AllocationLine[] | null;
}

export interface RentPayment {
  id: number;
  receiptNumber: string;
  leaseId: number;
  leaseNumber: string;
  tenantId: number;
  tenantName: string;
  unitNumber: string;
  propertyName: string;
  amount: number;
  allocatedAmount: number;
  advance: number;
  mode: RentPaymentMode;
  receivedOn: string;
  reference: string | null;
  note: string | null;
  voided: boolean;
  voidReason: string | null;
  recordedBy: string | null;
  createdAt: string;
  allocations: AllocationLine[] | null;
}

export interface PaymentInput {
  leaseId: number;
  invoiceId?: number;
  amount: number;
  mode: RentPaymentMode;
  receivedOn?: string;
  reference?: string;
  note?: string;
}

export interface StatementEntry {
  date: string;
  kind: "INVOICE" | "PAYMENT";
  refId: number;
  reference: string;
  description: string;
  debit: number | null;
  credit: number | null;
  balance: number;
}

export interface LeaseStatement {
  leaseId: number;
  leaseNumber: string;
  tenantName: string;
  totalBilled: number;
  totalPaid: number;
  closingBalance: number;
  entries: StatementEntry[];
}

export interface GenerateResult {
  month: string;
  created: number;
  skipped: number;
  failed: number;
}

export interface LeaseAlert {
  leaseId: number;
  leaseNumber: string;
  tenantName: string;
  unitNumber: string;
  propertyName: string;
  endDate: string;
  days: number;
  monthlyRent: number;
}

export interface UpcomingDue {
  invoiceId: number;
  invoiceNumber: string;
  leaseId: number;
  tenantName: string;
  unitNumber: string;
  dueDate: string;
  balance: number;
}

export interface DueRow {
  leaseId: number;
  leaseNumber: string;
  leaseStatus: LeaseStatus;
  tenantId: number;
  tenantName: string;
  tenantPhone: string | null;
  unitNumber: string;
  propertyName: string;
  outstanding: number;
  notYetDue: number;
  days0to30: number;
  days31to60: number;
  days61to90: number;
  over90: number;
  oldestDueDate: string | null;
  lastPaymentOn: string | null;
  openInvoices: number;
}

export interface RentalDashboard {
  asOf: string;
  totalUnits: number;
  occupiedUnits: number;
  noticeUnits: number;
  vacantUnits: number;
  maintenanceUnits: number;
  occupancyPercent: number;
  monthlyRentRoll: number;
  billedThisMonth: number;
  collectedThisMonth: number;
  outstanding: number;
  overdue: number;
  overdueInvoices: number;
  advances: number;
  depositsHeld: number;
  expiringSoon: LeaseAlert[];
  endedNeedsAction: LeaseAlert[];
  topDues: DueRow[];
  dueThisWeek: UpcomingDue[];
}

export interface OutstandingReport {
  asOf: string;
  total: number;
  notYetDue: number;
  days0to30: number;
  days31to60: number;
  days61to90: number;
  over90: number;
  rows: DueRow[];
}

export interface CollectionReport {
  from: string;
  to: string;
  total: number;
  payments: number;
  byMode: Partial<Record<RentPaymentMode, number>>;
  byMonth: { period: string; amount: number; payments: number }[];
  byProperty: { period: string; amount: number; payments: number }[];
}

export interface UnitIncomeReport {
  from: string;
  to: string;
  billed: number;
  collected: number;
  outstanding: number;
  rows: { unitId: number; unitNumber: string; propertyName: string; status: UnitStatus; currentTenant: string | null; billed: number; collected: number; outstanding: number }[];
}

export interface DepositReport {
  totalAgreed: number;
  totalHeld: number;
  totalPending: number;
  totalRefunded: number;
  rows: { leaseId: number; leaseNumber: string; leaseStatus: LeaseStatus; tenantName: string; unitNumber: string; propertyName: string; agreed: number; held: number; pendingToCollect: number; refunded: number; deductedOrAdjusted: number }[];
}
