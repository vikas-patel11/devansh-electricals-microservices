import { api, authRoute } from "./client";
import type { Challan, ChallanDirection, ChallanInput, ConvertChallanInput } from "@/types/challan";
import type { CashDay, CashMovement, DailyCashSummary, DailyOnlinePayments } from "@/types/daily-cash";
import type {
  Address,
  PaymentMethod,
  AddressInput,
  AdminUser,
  BestSeller,
  Brand,
  BrandInput,
  CategoryBrands,
  Cart,
  Category,
  CategoryInput,
  CompareResult,
  Inventory,
  InventoryFilter,
  InventorySummary,
  MonthTop,
  NotificationRecord,
  AccountEntry,
  AccountsSummary,
  OfflineSale,
  OfflineSaleInput,
  Party,
  PartyInput,
  PartyKind,
  PaymentMode,
  SaleReturnInput,
  ShopPaymentInfo,
  ShopSettings,
  PeriodRow,
  ProductTrend,
  Purchase,
  PurchaseInput,
  RankingGroup,
  RankingRow,
  RankingSort,
  SaleLine,
  SalesChannel,
  SalesSummary,
  StockInsights,
  Order,
  OrderSummary,
  PagedResponse,
  Payment,
  Product,
  ProductInput,
  ProductSort,
  ProductSummary,
  ProductVariant,
  SessionUser,
  Shipment,
  ShipmentStatus,
  StockMovement,
  UserProfile,
  VariantInput,
} from "@/types/api";

/**
 * Every endpoint the frontend uses, one function each, mapped 1:1 to a
 * backend controller method behind the API Gateway. Nothing here is invented:
 * if a backend endpoint doesn't exist, there is no function for it.
 */

// ─────────────────────────────────────────────────────────────── auth
export const authApi = {
  session: () => authRoute<SessionUser | null>("/api/auth/session"),
  login: (identifier: string, password: string) =>
    authRoute<SessionUser>("/api/auth/login", { identifier, password }),
  logout: () => authRoute<void>("/api/auth/logout", {}),
  register: (input: { firstName: string; lastName: string; email: string; mobile: string; password: string }) =>
    api<void>("/api/auth/register", { method: "POST", body: input }),
  verifyEmail: (token: string) => api<void>("/api/auth/verify-email", { query: { token } }),
  resendVerification: (email: string) =>
    api<void>("/api/auth/resend-verification", { method: "POST", query: { email }, body: {} }),
  forgotPassword: (email: string) => api<void>("/api/auth/forgot-password", { method: "POST", body: { email } }),
  resetPassword: (input: { email: string; otp: string; newPassword: string }) =>
    api<void>("/api/auth/reset-password", { method: "POST", body: input }),
};

// ─────────────────────────────────────────────────────────────── profile & addresses
export const profileApi = {
  get: () => api<UserProfile>("/api/users/profile"),
  update: (input: { firstName: string; lastName: string; mobile?: string }) =>
    api<UserProfile>("/api/users/profile", { method: "PUT", body: input }),
  changePassword: (input: { currentPassword: string; newPassword: string; confirmPassword: string }) =>
    api<void>("/api/users/change-password", { method: "POST", body: input }),
};

export const addressApi = {
  list: () => api<Address[]>("/api/users/addresses"),
  create: (input: AddressInput) => api<Address>("/api/users/addresses", { method: "POST", body: input }),
  update: (id: number, input: AddressInput) => api<Address>(`/api/users/addresses/${id}`, { method: "PUT", body: input }),
  remove: (id: number) => api<void>(`/api/users/addresses/${id}`, { method: "DELETE" }),
  setDefault: (id: number) => api<Address>(`/api/users/addresses/${id}/default`, { method: "PATCH" }),
};

// ─────────────────────────────────────────────────────────────── catalog (public)
export interface ProductSearchParams {
  query?: string;
  categoryId?: number;
  brandId?: number;
  page?: number;
  size?: number;
  sort?: ProductSort;
}

export const catalogApi = {
  search: (p: ProductSearchParams, signal?: AbortSignal) =>
    api<PagedResponse<ProductSummary>>("/api/products", { query: { ...p }, signal }),
  product: (id: number) => api<Product>(`/api/products/${id}`),
  related: (id: number, limit = 8) => api<ProductSummary[]>(`/api/products/${id}/related`, { query: { limit } }),
  variant: (id: number) => api<ProductVariant>(`/api/products/variants/${id}`),
  compare: (variantIds: number[]) => api<CompareResult>("/api/products/compare", { query: { variantIds } }),
  categories: () => api<Category[]>("/api/products/categories"),
  brands: () => api<Brand[]>("/api/products/brands"),
  categoryBrands: () => api<CategoryBrands[]>("/api/products/category-brands"),
};

// ─────────────────────────────────────────────────────────────── inventory
export const inventoryApi = {
  forVariant: (variantId: number) => api<Inventory>(`/api/inventory/${variantId}`),
  /** Public: best-selling products (ranks only) for storefront badges. */
  bestSellers: () => api<BestSeller[]>("/api/inventory/best-sellers"),
  /** Public: shop name and UPI ID for paying by QR at checkout. */
  shopPaymentInfo: () => api<ShopPaymentInfo>("/api/inventory/shop-info"),
  lowStock: () => api<Inventory[]>("/api/inventory/admin/low-stock"),
  list: (params: { search?: string; category?: string; brand?: string; product?: string; variantId?: number; filter?: InventoryFilter; page?: number; size?: number }) =>
    api<PagedResponse<Inventory>>("/api/inventory/admin/items", {
      query: { search: params.search || undefined, category: params.category || undefined, brand: params.brand || undefined, product: params.product || undefined, variantId: params.variantId, filter: params.filter ?? "ALL", page: params.page ?? 0, size: params.size ?? 20 },
    }),
  summary: () => api<InventorySummary>("/api/inventory/admin/summary"),
  movements: (variantId: number, page = 0, size = 20) =>
    api<PagedResponse<StockMovement>>(`/api/inventory/admin/${variantId}/movements`, { query: { page, size } }),
  recentMovements: (page = 0, size = 20) =>
    api<PagedResponse<StockMovement>>("/api/inventory/admin/movements", { query: { page, size } }),
  setDetails: (variantId: number, input: { hsnCode?: string }) =>
    api<Inventory>(`/api/inventory/admin/${variantId}/details`, { method: "PUT", body: input }),
  setThreshold: (variantId: number, lowStockThreshold: number) =>
    api<Inventory>(`/api/inventory/admin/${variantId}/threshold`, { method: "PUT", body: { lowStockThreshold } }),
  /** Product Service re-sends every variant so Inventory creates any missing records. Returns how many were sent. */
  resyncFromCatalog: () => api<number>("/api/products/admin/variants/resync-inventory", { method: "POST" }),
  stockIn: (input: { variantId: number; quantity: number; note?: string }) =>
    api<Inventory>("/api/inventory/admin/stock-in", { method: "POST", body: input }),
  adjust: (input: { variantId: number; delta: number; note?: string }) =>
    api<Inventory>("/api/inventory/admin/adjust", { method: "POST", body: input }),
};

// ─────────────────────────────────────────────────── shop sales, purchases & reports
type DateRange = { from?: string; to?: string };

export const shopApi = {
  dailyCash: (date: string) => api<DailyCashSummary>(`/api/inventory/admin/daily-cash/${date}`),
  saveCashDay: (date: string, input: { openingCash: number; countedCash: number | null; note: string; version: number | null }) =>
    api<CashDay>(`/api/inventory/admin/daily-cash/${date}`, { method: "PUT", body: input }),
  addCashMovement: (date: string, input: { direction: "IN" | "OUT"; amount: number; reason: string }) =>
    api<CashMovement>(`/api/inventory/admin/daily-cash/${date}/movements`, { method: "POST", body: input }),
  voidCashMovement: (date: string, id: number, reason: string) =>
    api<void>(`/api/inventory/admin/daily-cash/${date}/movements/${id}/void`, { method: "POST", body: { reason } }),
  // counter billing
  createBill: (input: OfflineSaleInput) => api<OfflineSale>("/api/inventory/admin/offline-sales", { method: "POST", body: input }),
  bills: (p: DateRange & { search?: string; page?: number; size?: number }) =>
    api<PagedResponse<OfflineSale>>("/api/inventory/admin/offline-sales", { query: { ...p, search: p.search || undefined } }),
  bill: (id: number) => api<OfflineSale>(`/api/inventory/admin/offline-sales/${id}`),
  returnItems: (id: number, input: SaleReturnInput) =>
    api<OfflineSale>(`/api/inventory/admin/offline-sales/${id}/returns`, { method: "POST", body: input }),
  voidBill: (id: number, reason: string) =>
    api<OfflineSale>(`/api/inventory/admin/offline-sales/${id}/void`, { method: "POST", body: { reason } }),
  ledger: (p: DateRange & { channel?: "ALL" | SalesChannel; search?: string; page?: number; size?: number }) =>
    api<PagedResponse<SaleLine>>("/api/inventory/admin/sales", { query: { ...p, search: p.search || undefined } }),
  // purchases
  createPurchase: (input: PurchaseInput) => api<Purchase>("/api/inventory/admin/purchases", { method: "POST", body: input }),
  purchases: (p: DateRange & { search?: string; supplierId?: number; page?: number; size?: number }) =>
    api<PagedResponse<Purchase>>("/api/inventory/admin/purchases", { query: { ...p, search: p.search || undefined } }),
  purchase: (id: number) => api<Purchase>(`/api/inventory/admin/purchases/${id}`),
  // reports (ADMIN)
  summary: (p: DateRange) => api<SalesSummary>("/api/inventory/admin/reports/summary", { query: p }),
  daily: (p: DateRange) => api<PeriodRow[]>("/api/inventory/admin/reports/daily", { query: p }),
  monthly: (year: number) => api<PeriodRow[]>("/api/inventory/admin/reports/monthly", { query: { year } }),
  ranking: (p: DateRange & { channel?: "ALL" | SalesChannel; groupBy: RankingGroup; sortBy: RankingSort; limit?: number }) =>
    api<RankingRow[]>("/api/inventory/admin/reports/ranking", { query: p }),
  productTrend: (productId: number, year: number) =>
    api<ProductTrend>("/api/inventory/admin/reports/product-trend", { query: { productId, year } }),
  monthlyTop: (year: number, perMonth = 5) => api<MonthTop[]>("/api/inventory/admin/reports/monthly-top", { query: { year, perMonth } }),
  stockInsights: (windowDays = 30, targetCoverDays = 15) =>
    api<StockInsights>("/api/inventory/admin/reports/stock-insights", { query: { windowDays, targetCoverDays } }),
  // customer accounts (udhaar) and suppliers share one API shape
  parties: (kind: PartyKind, p: { search?: string; dueOnly?: boolean; includeInactive?: boolean; sort?: "name" | "balance"; page?: number; size?: number }) =>
    api<PagedResponse<Party>>(`/api/inventory/admin/${partyPath(kind)}`, { query: { ...p, search: p.search || undefined } }),
  party: (kind: PartyKind, id: number) => api<Party>(`/api/inventory/admin/${partyPath(kind)}/${id}`),
  createParty: (kind: PartyKind, input: PartyInput) => api<Party>(`/api/inventory/admin/${partyPath(kind)}`, { method: "POST", body: input }),
  deleteParty: (kind: PartyKind, id: number) => api<void>(`/api/inventory/admin/${partyPath(kind)}/${id}`, { method: "DELETE" }),
  updateParty: (kind: PartyKind, id: number, input: PartyInput) =>
    api<Party>(`/api/inventory/admin/${partyPath(kind)}/${id}`, { method: "PUT", body: input }),
  statement: (kind: PartyKind, id: number, page = 0, size = 20) =>
    api<PagedResponse<AccountEntry>>(`/api/inventory/admin/${partyPath(kind)}/${id}/statement`, { query: { page, size } }),
  recordPayment: (kind: PartyKind, id: number, input: { amount: number; mode: PaymentMode; date?: string; note?: string }) =>
    api<AccountEntry>(`/api/inventory/admin/${partyPath(kind)}/${id}/payments`, { method: "POST", body: input }),
  accountsSummary: () => api<AccountsSummary>("/api/inventory/admin/accounts/summary"),
  // the shop's invoice settings
  settings: () => api<ShopSettings>("/api/inventory/admin/shop-settings"),
  saveSettings: (input: ShopSettings) => api<ShopSettings>("/api/inventory/admin/shop-settings", { method: "PUT", body: input }),
};

// ─────────────────────────────────────────────────────────────── delivery challans
export const challanApi = {
  create: (input: ChallanInput) => api<Challan>("/api/inventory/admin/challans", { method: "POST", body: input }),
  list: (p: { from?: string; to?: string; direction?: "ALL" | ChallanDirection; status?: string; search?: string; page?: number; size?: number }) =>
    api<PagedResponse<Challan>>("/api/inventory/admin/challans", { query: { ...p, search: p.search || undefined } }),
  get: (id: number) => api<Challan>(`/api/inventory/admin/challans/${id}`),
  recordReturn: (id: number, input: { items: { lineId: number; quantity: number }[]; note?: string }) =>
    api<Challan>(`/api/inventory/admin/challans/${id}/returns`, { method: "POST", body: input }),
  cancel: (id: number, reason: string) => api<Challan>(`/api/inventory/admin/challans/${id}/cancel`, { method: "POST", body: { reason } }),
  convertToBill: (id: number, input: ConvertChallanInput) =>
    api<OfflineSale>(`/api/inventory/admin/challans/${id}/convert-to-bill`, { method: "POST", body: input }),
};

function partyPath(kind: PartyKind) {
  return kind === "CUSTOMER" ? "customers" : "suppliers";
}

// ─────────────────────────────────────────────────────────────── cart
export const cartApi = {
  get: () => api<Cart>("/api/cart"),
  add: (variantId: number, quantity: number) =>
    api<Cart>("/api/cart/items", { method: "POST", body: { variantId, quantity } }),
  update: (variantId: number, quantity: number) =>
    api<Cart>(`/api/cart/items/${variantId}`, { method: "PUT", body: { quantity } }),
  remove: (variantId: number) => api<Cart>(`/api/cart/items/${variantId}`, { method: "DELETE" }),
  clear: () => api<void>("/api/cart", { method: "DELETE" }),
};

// ─────────────────────────────────────────────────────────────── orders
export const orderApi = {
  checkout: (
    input: {
      shippingAddressId: number;
      billingAddressId?: number;
      paymentMethod: PaymentMethod;
      paymentReference?: string;
      expectedTotal?: number;
    },
    idempotencyKey: string,
  ) =>
    api<Order>("/api/orders/checkout", { method: "POST", body: input, headers: { "Idempotency-Key": idempotencyKey } }),
  list: (page = 0, size = 10) => api<PagedResponse<OrderSummary>>("/api/orders", { query: { page, size } }),
  get: (id: number) => api<Order>(`/api/orders/${id}`),
  cancel: (id: number, reason?: string) => api<Order>(`/api/orders/${id}/cancel`, { method: "POST", body: { reason } }),
};

export const paymentApi = {
  forOrder: (orderId: number) => api<Payment>(`/api/payments/order/${orderId}`),
  daily: (date: string) => api<DailyOnlinePayments>("/api/payments/admin/daily", { query: { date } }),
};

export const shipmentApi = {
  forOrder: (orderId: number) => api<Shipment>(`/api/shipments/order/${orderId}`),
};

export const notificationApi = {
  mine: (page = 0, size = 20) => api<PagedResponse<NotificationRecord>>("/api/notifications", { query: { page, size } }),
};

// ─────────────────────────────────────────────────────────────── admin
export const adminApi = {
  // catalog
  createCategory: (input: CategoryInput) => api<Category>("/api/products/admin/categories", { method: "POST", body: input }),
  updateCategory: (id: number, input: CategoryInput) =>
    api<Category>(`/api/products/admin/categories/${id}`, { method: "PUT", body: input }),
  deactivateCategory: (id: number) => api<void>(`/api/products/admin/categories/${id}`, { method: "DELETE" }),
  createBrand: (input: BrandInput) => api<Brand>("/api/products/admin/brands", { method: "POST", body: input }),
  updateBrand: (id: number, input: BrandInput) => api<Brand>(`/api/products/admin/brands/${id}`, { method: "PUT", body: input }),
  deactivateBrand: (id: number) => api<void>(`/api/products/admin/brands/${id}`, { method: "DELETE" }),
  createProduct: (input: ProductInput) => api<Product>("/api/products/admin", { method: "POST", body: input }),
  updateProduct: (id: number, input: ProductInput) => api<Product>(`/api/products/admin/${id}`, { method: "PUT", body: input }),
  deactivateProduct: (id: number) => api<void>(`/api/products/admin/${id}`, { method: "DELETE" }),
  createVariant: (input: VariantInput) => api<ProductVariant>("/api/products/admin/variants", { method: "POST", body: input }),
  updateVariant: (id: number, input: VariantInput) =>
    api<ProductVariant>(`/api/products/admin/variants/${id}`, { method: "PUT", body: input }),
  deactivateVariant: (id: number) => api<void>(`/api/products/admin/variants/${id}`, { method: "DELETE" }),
  // orders
  orders: (status: string | undefined, page: number, size = 20) =>
    api<PagedResponse<OrderSummary>>("/api/orders/admin", { query: { status, page, size } }),
  order: (id: number) => api<Order>(`/api/orders/admin/${id}`),
  cancelOrder: (id: number, reason?: string) =>
    api<Order>(`/api/orders/admin/${id}/cancel`, { method: "POST", body: { reason } }),
  // payments
  payment: (paymentId: number) => api<Payment>(`/api/payments/admin/${paymentId}`),
  paymentForOrder: (orderId: number) => api<Payment>(`/api/payments/order/${orderId}`),
  reconcile: (paymentId: number) => api<Payment>(`/api/payments/admin/${paymentId}/reconcile`, { method: "POST" }),
  manualPayment: (paymentId: number, action: "confirm" | "reject" | "accept-cod" | "mark-refunded") =>
    api<Payment>(`/api/payments/admin/${paymentId}/${action}`, { method: "POST" }),
  refund: (paymentId: number, amount: number | undefined, reason: string) =>
    api<Payment>(`/api/payments/admin/${paymentId}/refund`, { method: "POST", body: { amount, reason } }),
  // shipping
  shipments: (status: string | undefined, page: number, size = 20) =>
    api<PagedResponse<Shipment>>("/api/shipments/admin", { query: { status, page, size } }),
  shipmentForOrder: (orderId: number) => api<Shipment>(`/api/shipments/order/${orderId}`),
  dispatch: (shipmentId: number, input: { courierName?: string; trackingNumber?: string; location?: string }) =>
    api<Shipment>(`/api/shipments/admin/${shipmentId}/dispatch`, { method: "POST", body: input }),
  updateShipment: (shipmentId: number, input: { status: ShipmentStatus; location?: string; note?: string }) =>
    api<Shipment>(`/api/shipments/admin/${shipmentId}/status`, { method: "PATCH", body: input }),
  // users
  users: (page: number, size = 20) => api<PagedResponse<AdminUser>>("/api/admin/users", { query: { page, size } }),
  disableUser: (id: number) => api<AdminUser>(`/api/admin/users/${id}/disable`, { method: "PATCH" }),
  enableUser: (id: number) => api<AdminUser>(`/api/admin/users/${id}/enable`, { method: "PATCH" }),
  // notifications
  notifications: (status: string | undefined, page: number, size = 20) =>
    api<PagedResponse<NotificationRecord>>("/api/notifications/admin", { query: { status, page, size } }),
  retryNotification: (id: number) => api<NotificationRecord>(`/api/notifications/admin/${id}/retry`, { method: "POST" }),
};
