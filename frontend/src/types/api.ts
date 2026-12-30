/**
 * Types mirroring the Spring Boot DTOs exactly as they are serialized by the
 * backend (Jackson defaults: BigDecimal → number, LocalDateTime → ISO string
 * without zone, Lombok boolean `isX` getters → property "x").
 */

// ───────────────────────────────────────────────────────── Devansh Common
export interface ApiError {
  statusCode: number;
  errorCode: string;
  details?: string;
  validationErrors?: Record<string, string> | null;
}

export interface ApiResponse<T> {
  success: boolean;
  message: string;
  data?: T;
  error?: ApiError;
  timestamp?: string;
}

export interface PagedResponse<T> {
  content: T[];
  pageNo: number;
  pageSize: number;
  totalElements: number;
  totalPages: number;
  last: boolean;
}

export type UserRole = "CUSTOMER" | "ADMIN" | "SELLER";

// ───────────────────────────────────────────────────────── User Service
export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  userId: number;
  email: string;
  firstName: string;
  lastName: string;
  role: UserRole;
}

/** What the BFF exposes to the browser — never the tokens themselves. */
export interface SessionUser {
  userId: number;
  email: string;
  firstName: string;
  lastName: string;
  role: UserRole;
}

export interface UserProfile {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  mobile: string;
  role: UserRole;
  emailVerified: boolean;
}

export interface Address {
  id: number;
  label: string | null;
  recipientName: string;
  phone: string;
  line1: string;
  line2: string | null;
  city: string;
  state: string;
  pincode: string;
  country: string;
  /** Lombok `isDefault` serializes as "default". */
  default: boolean;
}

export interface AddressInput {
  label?: string;
  recipientName: string;
  phone: string;
  line1: string;
  line2?: string;
  city: string;
  state: string;
  pincode: string;
  country?: string;
  makeDefault: boolean;
}

export interface AdminUser {
  id: number;
  firstName: string;
  lastName: string;
  email: string;
  mobile: string;
  role: UserRole;
  emailVerified: boolean;
  enabled: boolean;
  accountDisabled: boolean;
  createdAt: string;
}

// ───────────────────────────────────────────────────────── Product Service
export interface Category {
  id: number;
  name: string;
  description: string | null;
  imageUrl: string | null;
  active: boolean;
  createdAt: string;
}

export interface Brand {
  id: number;
  name: string;
  logoUrl: string | null;
  description: string | null;
  active: boolean;
  createdAt: string;
}

export type VariantStatus = "ACTIVE" | "INACTIVE" | "OUT_OF_STOCK" | "DISCONTINUED";

export interface ProductVariant {
  id: number;
  productId: number;
  productName: string;
  brandId: number;
  brandName: string;
  sku: string;
  price: number;
  discountPrice: number | null;
  effectivePrice: number;
  gstPercentage: number | null;
  specifications: string | null;
  unit: string | null;
  size: string | null;
  color: string | null;
  weight: number | null;
  status: VariantStatus;
  createdAt: string;
}

export interface Product {
  id: number;
  name: string;
  description: string | null;
  categoryId: number;
  categoryName: string;
  imageUrls: string[];
  active: boolean;
  variants: ProductVariant[];
  createdAt: string;
}

export interface BrandChip {
  id: number;
  name: string;
  logoUrl: string | null;
}

export interface ProductSummary {
  id: number;
  name: string;
  description: string | null;
  categoryId?: number;
  categoryName: string;
  imageUrls: string[];
  active: boolean;
  lowestPrice: number | null;
  /** MRP of the cheapest variant; equals lowestPrice when it has no discount. */
  lowestPriceMrp?: number | null;
  /** Biggest discount among variants, whole percent. */
  maxDiscountPercent?: number;
  variantCount: number;
  brands?: BrandChip[];
  sizes?: string[];
  colors?: string[];
}

export interface CategoryBrands {
  categoryId: number;
  productCount: number;
  brands: (BrandChip & { productCount: number })[];
}

/** Public best-seller rank (no sales figures). */
export interface BestSeller {
  productId: number;
  categoryName: string | null;
  overallRank: number;
  categoryRank: number;
}

export interface CompareResult {
  variants: ProductVariant[];
  productName: string;
  categoryName: string;
}

export interface CategoryInput {
  name: string;
  description?: string;
  imageUrl?: string;
}

export interface BrandInput {
  name: string;
  description?: string;
  logoUrl?: string;
}

export interface ProductInput {
  name: string;
  description?: string;
  categoryId: number;
  imageUrls: string[];
}

export interface VariantInput {
  productId: number;
  brandId: number;
  sku: string;
  price: number;
  discountPrice?: number | null;
  gstPercentage?: number | null;
  specifications?: string;
  unit: string;
  size?: string;
  color?: string;
  weight?: number | null;
}

export type ProductSort = "newest" | "name";

// ───────────────────────────────────────────────────────── Inventory Service
export interface Inventory {
  variantId: number;
  productId: number;
  sku: string;
  productName: string | null;
  brandName: string | null;
  categoryName: string | null;
  variantLabel: string | null;
  /** Before GST. */
  sellingPrice: number | null;
  gstPercentage: number | null;
  hsnCode: string | null;
  averageCost: number | null;
  lastPurchaseCost: number | null;
  availableQuantity: number;
  reservedQuantity: number;
  totalQuantity: number;
  lowStockThreshold: number;
  lowStock: boolean;
  active: boolean;
  updatedAt: string;
}

export type InventoryFilter = "ALL" | "IN_STOCK" | "LOW" | "OUT" | "INACTIVE";

// ───────────────────────────────────── Shop sales, purchases & reports (Inventory Service)
export type SalesChannel = "ONLINE" | "OFFLINE";
export type PaymentMode = "CASH" | "UPI" | "CARD" | "BANK_TRANSFER" | "CREDIT";

export interface SaleLine {
  id: number;
  channel: SalesChannel;
  saleDate: string;
  variantId: number;
  productId: number | null;
  sku: string;
  productName: string | null;
  brandName: string | null;
  categoryName: string | null;
  variantLabel: string | null;
  quantity: number;
  unitPrice: number;
  gstPercentage: number;
  taxableAmount: number;
  gstAmount: number;
  totalAmount: number;
  orderId: number | null;
  offlineSaleId: number | null;
  reversal: boolean;
  createdAt: string;
  hsnCode: string | null;
  returnId: number | null;
  reversesEntryId: number | null;
  /** Bill detail only: units of this line that can still be returned. */
  returnableQuantity: number | null;
}

export type RefundMode = "CASH" | "UPI" | "CARD" | "BANK_TRANSFER" | "ACCOUNT";

export interface SaleReturn {
  id: number;
  returnNumber: string;
  offlineSaleId: number;
  returnDate: string;
  refundMode: RefundMode;
  itemCount: number;
  taxableAmount: number;
  gstAmount: number;
  totalAmount: number;
  reason: string | null;
  createdAt: string;
  lines: SaleLine[];
}

export interface OfflineSale {
  id: number;
  billNumber: string;
  saleDate: string;
  customerName: string | null;
  customerPhone: string | null;
  paymentMode: PaymentMode;
  itemCount: number;
  taxableAmount: number;
  gstAmount: number;
  totalAmount: number;
  status: "COMPLETED" | "PARTIALLY_RETURNED" | "RETURNED" | "VOIDED";
  note: string | null;
  voidReason: string | null;
  voidedAt: string | null;
  createdAt: string;
  lines: SaleLine[] | null;
  customerId: number | null;
  customerGstin: string | null;
  placeOfSupply: string | null;
  interState: boolean | null;
  amountPaid: number;
  returnedAmount: number;
  returns: SaleReturn[] | null;
  /** False for a bill made without GST. */
  withGst: boolean;
}

export interface SaleReturnInput {
  refundMode: RefundMode;
  reason: string;
  items: { saleLineId: number; quantity: number }[];
}

export interface OfflineSaleInput {
  customerName?: string;
  customerPhone?: string;
  paymentMode: PaymentMode;
  saleDate?: string;
  note?: string;
  items: { variantId: number; quantity: number; pricePerUnit: number; gstPercentage?: number }[];
  customerId?: number;
  customerGstin?: string;
  placeOfSupply?: string;
  /** CREDIT bills: part paid now. */
  amountPaid?: number;
  /** True for a GST tax invoice; false bills without GST. */
  withGst?: boolean;
}

export interface Purchase {
  id: number;
  supplierName: string;
  supplierInvoiceNumber: string | null;
  purchaseDate: string;
  itemCount: number;
  totalAmount: number;
  note: string | null;
  createdAt: string;
  lines:
    | { variantId: number; sku: string; productName: string | null; variantLabel: string | null; quantity: number; unitCost: number; lineTotal: number; gstPercentage: number | null; gstAmount: number | null }[]
    | null;
  supplierId: number | null;
  gstAmount: number;
  grandTotal: number;
  amountPaid: number | null;
  withGst: boolean;
}

export interface PurchaseInput {
  supplierId?: number;
  supplierName?: string;
  supplierInvoiceNumber?: string;
  purchaseDate?: string;
  note?: string;
  items: { variantId: number; quantity: number; unitCost: number; gstPercentage?: number }[];
  amountPaid?: number;
  paymentMode?: PaymentMode;
  withGst?: boolean;
}

export type PartyKind = "CUSTOMER" | "SUPPLIER";

export interface Party {
  id: number;
  type: PartyKind;
  name: string;
  phone: string | null;
  email: string | null;
  gstin: string | null;
  address: string | null;
  stateCode: string | null;
  creditLimit: number | null;
  /** Customer: what they owe the shop. Supplier: what the shop owes them. Negative = advance. */
  balance: number;
  note: string | null;
  active: boolean;
  createdAt: string;
}

export interface PartyInput {
  name: string;
  phone?: string;
  email?: string;
  gstin?: string;
  address?: string;
  stateCode?: string;
  creditLimit?: number;
  openingBalance?: number;
  note?: string;
  active?: boolean;
}

export type AccountEntryType =
  | "OPENING_BALANCE"
  | "SALE"
  | "SALE_RETURN"
  | "SALE_CANCELLED"
  | "PAYMENT_RECEIVED"
  | "REFUND_PAID"
  | "PURCHASE"
  | "PAYMENT_MADE"
  | "ADJUSTMENT";

export interface AccountEntry {
  id: number;
  type: AccountEntryType;
  entryDate: string;
  amount: number;
  balanceAfter: number;
  paymentMode: PaymentMode | null;
  referenceType: string | null;
  referenceId: number | null;
  referenceNumber: string | null;
  note: string | null;
  createdAt: string;
}

export interface AccountsSummary {
  receivable: number;
  customersWithDues: number;
  customerAdvances: number;
  payable: number;
  suppliersWithDues: number;
  supplierAdvances: number;
}

export interface ShopSettings {
  legalName: string | null;
  tradeName: string | null;
  gstin: string | null;
  addressLine1: string | null;
  addressLine2: string | null;
  city: string | null;
  state: string | null;
  stateCode: string | null;
  pincode: string | null;
  phone: string | null;
  email: string | null;
  invoicePrefix: string | null;
  creditNotePrefix: string | null;
  bankName: string | null;
  bankAccountNumber: string | null;
  bankIfsc: string | null;
  upiId: string | null;
  invoiceTerms: string | null;
  gstReady?: boolean | null;
  nonGstPrefix: string | null;
}

export interface ShopPaymentInfo {
  payeeName: string | null;
  /** Null when the shop hasn't set up UPI yet. */
  upiId: string | null;
}

export interface ChannelTotals {
  units: number;
  revenue: number;
  taxable: number;
  gst: number;
  cost: number;
  profit: number;
  costCoveragePct: number;
  tickets: number;
}

export interface SalesSummary {
  from: string;
  to: string;
  online: ChannelTotals;
  offline: ChannelTotals;
  combined: ChannelTotals;
  purchaseAmount: number;
  purchaseCount: number;
  purchasedUnits: number;
}

export interface PeriodRow {
  date: string | null;
  month: number | null;
  onlineUnits: number;
  offlineUnits: number;
  units: number;
  onlineRevenue: number;
  offlineRevenue: number;
  revenue: number;
  profit: number;
  purchaseAmount: number;
}

export type RankingGroup = "PRODUCT" | "VARIANT" | "BRAND" | "CATEGORY";
export type RankingSort = "UNITS" | "REVENUE" | "PROFIT";

export interface RankingRow {
  key: string;
  name: string;
  productId: number | null;
  variantId: number | null;
  sku: string | null;
  variantLabel: string | null;
  brandName: string | null;
  units: number;
  onlineUnits: number;
  offlineUnits: number;
  revenue: number;
  profit: number | null;
  marginPct: number | null;
  revenueSharePct: number | null;
  purchasedUnits: number | null;
  availableQuantity: number | null;
  avgDailyUnits: number | null;
  daysOfCover: number | null;
}

export interface ProductTrend {
  productId: number;
  productName: string | null;
  year: number;
  months: { month: number; units: number; revenue: number; onlineUnits: number; offlineUnits: number }[];
  bestMonth: number | null;
  worstMonth: number | null;
  totalUnits: number;
  totalRevenue: number;
  models: { variantId: number; sku: string; variantLabel: string | null; brandName: string | null; units: number; revenue: number }[];
}

export interface MonthTop {
  month: number;
  products: { productId: number | null; productName: string | null; units: number; revenue: number }[];
}

export interface StockInsight {
  variantId: number;
  productId: number | null;
  sku: string;
  productName: string | null;
  variantLabel: string | null;
  brandName: string | null;
  availableQuantity: number;
  unitsSold: number;
  avgDailyUnits: number;
  daysOfCover: number | null;
  lastSoldOn: string | null;
  stockValue: number | null;
  suggestedOrderQty: number | null;
}

export interface StockInsights {
  windowDays: number;
  targetCoverDays: number;
  reorder: StockInsight[];
  slowMovers: StockInsight[];
  slowMoverStockValue: number;
}

export interface InventorySummary {
  trackedVariants: number;
  inStock: number;
  lowStock: number;
  outOfStock: number;
  inactive: number;
  unitsAvailable: number;
  unitsReserved: number;
}

export type StockMovementType =
  | "STOCK_IN"
  | "ADJUSTMENT_INCREASE"
  | "ADJUSTMENT_DECREASE"
  | "RESERVED"
  | "RESERVATION_RELEASED"
  | "RESERVATION_CONFIRMED"
  | "CANCELLATION_RESTOCK";

export interface StockMovement {
  id: number;
  variantId: number;
  type: StockMovementType;
  quantity: number;
  referenceOrderId: number | null;
  note: string | null;
  createdAt: string;
}

// ───────────────────────────────────────────────────────── Cart Service
export interface CartItem {
  variantId: number;
  sku: string | null;
  productName: string | null;
  brandName: string | null;
  unitPrice: number | null;
  quantity: number;
  lineTotal: number;
  /** False when Product Service was unreachable and the line shows a cached price. */
  priceVerified: boolean;
}

export interface Cart {
  customerId: number;
  items: CartItem[];
  itemCount: number;
  subtotal: number;
  removedUnavailableItems: number[];
}

// ───────────────────────────────────────────────────────── Order Service
export type OrderStatus =
  | "PENDING"
  | "STOCK_RESERVATION_PENDING"
  | "STOCK_RESERVED"
  | "STOCK_REJECTED"
  | "PAYMENT_PENDING"
  | "PAYMENT_PROCESSING"
  | "PAYMENT_FAILED"
  | "CONFIRMED"
  | "CANCELLATION_PENDING"
  | "CANCELLED"
  | "COMPLETED";

export interface OrderAddress {
  recipientName: string;
  phone: string;
  line1: string;
  line2: string | null;
  city: string;
  state: string;
  pincode: string;
  country: string;
}

export interface OrderItem {
  variantId: number;
  sku: string;
  productName: string;
  brandName: string | null;
  quantity: number;
  unitPrice: number;
  gstPercentage: number;
  lineSubtotal: number;
  lineGstAmount: number;
  lineTotal: number;
}

export interface Order {
  id: number;
  orderNumber: string;
  status: OrderStatus;
  items: OrderItem[];
  subtotal: number;
  gstAmount: number;
  shippingCharge: number;
  discountAmount: number;
  totalAmount: number;
  shippingAddress: OrderAddress | null;
  billingAddress: OrderAddress | null;
  cancelReason: string | null;
  /** Null on orders placed before checkout offered a choice. */
  paymentMethod?: PaymentMethod | null;
  /** UPI transaction ID the customer entered after paying by QR. */
  paymentReference?: string | null;
  failureReason: string | null;
  dispatched: boolean;
  trackingNumber: string | null;
  createdAt: string;
}

export interface OrderSummary {
  id: number;
  orderNumber: string;
  status: OrderStatus;
  itemCount: number;
  totalAmount: number;
  createdAt: string;
}

// ───────────────────────────────────────────────────────── Payment Service
export type PaymentStatus = "INITIATED" | "PENDING" | "SUCCESS" | "FAILED" | "UNKNOWN" | "REFUND_PENDING" | "REFUNDED";

export type PaymentMethod = "UPI" | "COD";

export interface Payment {
  id: number;
  orderId: number;
  orderNumber: string;
  amount: number;
  status: PaymentStatus;
  provider: "MOCK" | "RAZORPAY" | "MANUAL";
  paymentMethod: PaymentMethod | null;
  codAccepted: boolean;
  providerPaymentId: string | null;
  providerOrderId: string | null;
  attempts: number;
  failureReason: string | null;
  history: { status: PaymentStatus; source: string | null; detail: string | null; at: string }[];
  refunds: { id: number; amount: number; status: string; reason: string | null; createdAt: string }[];
  createdAt: string;
}

// ───────────────────────────────────────────────────────── Shipping Service
export type ShipmentStatus =
  | "CREATED"
  | "DISPATCHED"
  | "IN_TRANSIT"
  | "OUT_FOR_DELIVERY"
  | "DELIVERED"
  | "DELIVERY_FAILED"
  | "CANCELLED";

export interface Shipment {
  id: number;
  shipmentNumber: string;
  orderId: number;
  orderNumber: string;
  status: ShipmentStatus;
  courierName: string | null;
  trackingNumber: string | null;
  itemCount: number;
  orderValue: number | null;
  recipientName: string;
  phone: string;
  line1: string;
  line2: string | null;
  city: string;
  state: string;
  pincode: string;
  country: string;
  dispatchedAt: string | null;
  deliveredAt: string | null;
  createdAt: string;
  tracking: { status: ShipmentStatus; location: string | null; note: string | null; at: string }[];
}

// ───────────────────────────────────────────────────────── Notification Service
export interface NotificationRecord {
  id: number;
  userId: number | null;
  channel: string;
  templateKey: string;
  subject: string | null;
  recipient: string | null;
  status: "PENDING" | "SENT" | "FAILED" | "ABANDONED";
  attempts: number;
  lastError: string | null;
  nextAttemptAt: string | null;
  sentAt: string | null;
  createdAt: string;
}
