import { api, apiBlob } from "./client";
import type { PagedResponse } from "@/types/api";
import type {
  DepositSummary,
  DepositTxnType,
  DepositReport,
  ElectricityHistory,
  ElectricityHistoryInput,
  GenerateResult,
  InvoiceStatus,
  Lease,
  LeaseInput,
  LeaseStatement,
  LeaseStatus,
  OutstandingReport,
  PaymentInput,
  PropertyInput,
  RentalDashboard,
  RentalProperty,
  RentalUnit,
  RentChange,
  RentInvoice,
  RentPayment,
  RentPaymentMode,
  CollectionReport,
  Tenant,
  TenantDocument,
  TenantDocumentInput,
  TenantInput,
  UnitIncomeReport,
  UnitInput,
  UnitStatus,
} from "@/types/rental";

/** Rental Service, behind the gateway at /api/rentals/** (ADMIN only). One function per backend endpoint. */
const R = "/api/rentals";

export async function allRentalPages<T extends { id: number }>(load: (page: number) => Promise<PagedResponse<T>>): Promise<T[]> {
  const rows: T[] = [];
  const ids = new Set<number>();
  for (let page = 0; ; page++) {
    const result = await load(page);
    if (result.pageNo !== page || (!result.last && result.content.length === 0)) throw new Error("Incomplete paginated results");
    for (const row of result.content) {
      if (ids.has(row.id)) throw new Error("Results changed while loading");
      ids.add(row.id);
      rows.push(row);
    }
    if (result.last) return rows;
  }
}

export const rentalApi = {
  // properties & units
  properties: () => api<RentalProperty[]>(`${R}/properties`),
  createProperty: (input: PropertyInput) => api<RentalProperty>(`${R}/properties`, { method: "POST", body: input }),
  updateProperty: (id: number, input: PropertyInput) => api<RentalProperty>(`${R}/properties/${id}`, { method: "PUT", body: input }),
  units: (p: { propertyId?: number; status?: UnitStatus; search?: string; includeInactive?: boolean } = {}) =>
    api<RentalUnit[]>(`${R}/units`, { query: { ...p } }),
  unitCapabilities: () => api<{ ownerOccupied: boolean }>(`${R}/units/capabilities`),
  createUnit: (input: UnitInput) => api<RentalUnit>(`${R}/units`, { method: "POST", body: input }),
  updateUnit: (id: number, input: UnitInput) => api<RentalUnit>(`${R}/units/${id}`, { method: "PUT", body: input }),
  setUnitStatus: (id: number, status: "VACANT" | "MAINTENANCE") =>
    api<RentalUnit>(`${R}/units/${id}/status`, { method: "PATCH", body: { status } }),
  electricityHistory: (id: number) => api<ElectricityHistory>(`${R}/units/${id}/electricity-history`),
  updateElectricityHistory: (id: number, version: number, entries: ElectricityHistoryInput[], billUploads: boolean) =>
    api<ElectricityHistory>(`${R}/units/${id}/electricity-history`, { method: "PUT", body: { version, entries, billUploads } }),
  downloadElectricityBill: (unitId: number, billId: string) =>
    apiBlob(`${R}/units/${unitId}/electricity-bills/${billId}`),

  // tenants
  tenants: (p: { search?: string; includeInactive?: boolean; page?: number; size?: number } = {}) =>
    api<PagedResponse<Tenant>>(`${R}/tenants`, { query: { ...p } }),
  tenant: (id: number) => api<Tenant>(`${R}/tenants/${id}`),
  createTenant: (input: TenantInput) => api<Tenant>(`${R}/tenants`, { method: "POST", body: input }),
  updateTenant: (id: number, input: TenantInput) => api<Tenant>(`${R}/tenants/${id}`, { method: "PUT", body: input }),
  documents: (tenantId: number) => api<TenantDocument[]>(`${R}/tenants/${tenantId}/documents`),
  addDocument: (tenantId: number, input: TenantDocumentInput) =>
    api<TenantDocument>(`${R}/tenants/${tenantId}/documents`, { method: "POST", body: input }),
  updateDocument: (tenantId: number, id: number, input: TenantDocumentInput) =>
    api<TenantDocument>(`${R}/tenants/${tenantId}/documents/${id}`, { method: "PUT", body: input }),
  deleteDocument: (tenantId: number, id: number) => api<void>(`${R}/tenants/${tenantId}/documents/${id}`, { method: "DELETE" }),

  // leases
  leaseCapabilities: () => api<{ rentDueTiming: boolean }>(`${R}/leases/capabilities`),
  leases: (p: { status?: LeaseStatus; propertyId?: number; unitId?: number; tenantId?: number; search?: string; page?: number; size?: number } = {}) =>
    api<PagedResponse<Lease>>(`${R}/leases`, { query: { ...p } }),
  lease: (id: number) => api<Lease>(`${R}/leases/${id}`),
  createLease: (input: LeaseInput) => api<Lease>(`${R}/leases`, { method: "POST", body: input }),
  updateLease: (id: number, input: LeaseInput) => api<Lease>(`${R}/leases/${id}`, { method: "PUT", body: input }),
  deleteDraft: (id: number) => api<void>(`${R}/leases/${id}`, { method: "DELETE" }),
  activate: (id: number) => api<Lease>(`${R}/leases/${id}/activate`, { method: "POST" }),
  notice: (id: number, input: { noticeGivenOn: string; vacateOn: string; note?: string }) =>
    api<Lease>(`${R}/leases/${id}/notice`, { method: "POST", body: input }),
  withdrawNotice: (id: number) => api<Lease>(`${R}/leases/${id}/withdraw-notice`, { method: "POST" }),
  close: (id: number, input: { closedOn: string; reason?: string }) => api<Lease>(`${R}/leases/${id}/close`, { method: "POST", body: input }),
  renew: (id: number, input: { startDate?: string; endDate: string; monthlyRent: number; securityDeposit?: number; escalationPercent?: number; escalationIntervalMonths?: number; transferDeposit?: boolean; notes?: string }) =>
    api<Lease>(`${R}/leases/${id}/renew`, { method: "POST", body: input }),
  rentChanges: (id: number) => api<RentChange[]>(`${R}/leases/${id}/rent-changes`),
  changeRent: (id: number, input: { effectiveFrom: string; newRent: number; reason?: string }) =>
    api<RentChange>(`${R}/leases/${id}/rent-changes`, { method: "POST", body: input }),
  updateRentChange: (id: number, changeId: number, input: { effectiveFrom: string; newRent: number; reason?: string }) =>
    api<RentChange>(`${R}/leases/${id}/rent-changes/${changeId}`, { method: "PUT", body: input }),
  deleteRentChange: (id: number, changeId: number) =>
    api<void>(`${R}/leases/${id}/rent-changes/${changeId}`, { method: "DELETE" }),
  deposit: (id: number) => api<DepositSummary>(`${R}/leases/${id}/deposit`),
  addDeposit: (id: number, input: { type: DepositTxnType; amount: number; txnDate?: string; mode?: RentPaymentMode; reference?: string; note?: string }) =>
    api<DepositSummary>(`${R}/leases/${id}/deposit`, { method: "POST", body: input }),
  statement: (id: number) => api<LeaseStatement>(`${R}/leases/${id}/statement`),

  // invoices & payments
  invoices: (p: { status?: InvoiceStatus; openOnly?: boolean; leaseId?: number; tenantId?: number; propertyId?: number; month?: string; page?: number; size?: number } = {}) =>
    api<PagedResponse<RentInvoice>>(`${R}/invoices`, { query: { ...p } }),
  invoice: (id: number) => api<RentInvoice>(`${R}/invoices/${id}`),
  generate: (month: string) => api<GenerateResult>(`${R}/invoices/generate`, { method: "POST", body: { month } }),
  addCharge: (input: { leaseId: number; description: string; amount: number; applyGst: boolean; dueDate?: string; notes?: string }) =>
    api<RentInvoice>(`${R}/invoices/charges`, { method: "POST", body: input }),
  waive: (id: number, amount: number, reason: string) => api<RentInvoice>(`${R}/invoices/${id}/waive`, { method: "POST", body: { amount, reason } }),
  cancelInvoice: (id: number, reason: string) => api<RentInvoice>(`${R}/invoices/${id}/cancel`, { method: "POST", body: { reason } }),
  remind: (id: number) => api<void>(`${R}/invoices/${id}/remind`, { method: "POST" }),
  payments: (p: { leaseId?: number; tenantId?: number; from?: string; to?: string; includeVoided?: boolean; page?: number; size?: number } = {}) =>
    api<PagedResponse<RentPayment>>(`${R}/payments`, { query: { ...p } }),
  payment: (id: number) => api<RentPayment>(`${R}/payments/${id}`),
  recordPayment: (input: PaymentInput) => api<RentPayment>(`${R}/payments`, { method: "POST", body: input }),
  voidPayment: (id: number, reason: string) => api<RentPayment>(`${R}/payments/${id}/void`, { method: "POST", body: { reason } }),

  // dashboard, reports & jobs
  dashboard: () => api<RentalDashboard>(`${R}/dashboard`),
  outstanding: () => api<OutstandingReport>(`${R}/reports/outstanding`),
  collections: (from: string, to: string) => api<CollectionReport>(`${R}/reports/collections`, { query: { from, to } }),
  unitIncome: (from: string, to: string) => api<UnitIncomeReport>(`${R}/reports/unit-income`, { query: { from, to } }),
  depositReport: () => api<DepositReport>(`${R}/reports/deposits`),
  runBilling: () => api<void>(`${R}/jobs/billing`, { method: "POST" }),
  runReminders: () => api<{ dueSoon: number; overdue: number; leaseExpiring: number }>(`${R}/jobs/reminders`, { method: "POST" }),
};
