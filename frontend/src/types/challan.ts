/** Delivery challans (Inventory Service). */
import type { PartyKind, PaymentMode } from "./api";

export type ChallanDirection = "OUTWARD" | "INWARD";
export type ChallanPurpose =
  | "SUPPLY"
  | "SALE_ON_APPROVAL"
  | "REPAIR"
  | "JOB_WORK"
  | "STOCK_TRANSFER"
  | "DEMO"
  | "SAMPLE"
  | "RETURN_TO_SUPPLIER"
  | "OTHER";
export type ChallanStatus = "ISSUED" | "PARTIALLY_RETURNED" | "RETURNED" | "BILLED" | "CANCELLED";

export interface ChallanLine {
  id: number;
  variantId: number | null;
  sku: string | null;
  description: string;
  hsnCode: string | null;
  unit: string;
  quantity: number;
  rate: number;
  amount: number;
  gstPercentage: number;
  gstAmount: number;
  returnedQuantity: number;
}

export interface Challan {
  id: number;
  challanNumber: string;
  challanDate: string;
  direction: ChallanDirection;
  purpose: ChallanPurpose;
  status: ChallanStatus;
  partyType: PartyKind | null;
  partyId: number | null;
  partyName: string;
  partyAddress: string | null;
  partyPhone: string | null;
  partyGstin: string | null;
  partyStateCode: string | null;
  referenceNumber: string | null;
  vehicleNumber: string | null;
  transporterName: string | null;
  ewayBillNumber: string | null;
  returnable: boolean;
  expectedReturnDate: string | null;
  affectsStock: boolean;
  showRates: boolean;
  withGst: boolean;
  totalQuantity: number;
  taxableAmount: number;
  gstAmount: number;
  totalAmount: number;
  notes: string | null;
  cancelReason: string | null;
  offlineSaleId: number | null;
  billNumber: string | null;
  createdAt: string;
  lines: ChallanLine[] | null;
}

export interface ChallanLineInput {
  variantId?: number;
  description?: string;
  hsnCode?: string;
  unit?: string;
  quantity: number;
  rate?: number;
  gstPercentage?: number;
}

export interface ChallanInput {
  direction: ChallanDirection;
  purpose: ChallanPurpose;
  challanDate?: string;
  partyType?: PartyKind;
  partyId?: number;
  partyName?: string;
  partyAddress?: string;
  partyPhone?: string;
  partyGstin?: string;
  partyStateCode?: string;
  referenceNumber?: string;
  vehicleNumber?: string;
  transporterName?: string;
  ewayBillNumber?: string;
  returnable: boolean;
  expectedReturnDate?: string;
  affectsStock: boolean;
  showRates: boolean;
  withGst: boolean;
  notes?: string;
  items: ChallanLineInput[];
}

export interface ConvertChallanInput {
  paymentMode: PaymentMode;
  amountPaid?: number;
  withGst?: boolean;
}

/** What each purpose means, and sensible defaults for the form. */
export const PURPOSES: Record<ChallanPurpose, { label: string; help: string; direction: ChallanDirection; returnable: boolean; showRates: boolean }> = {
  SUPPLY: { label: "Supply (bill later)", help: "Goods delivered now; the bill is made later, e.g. a monthly bill for a contractor.", direction: "OUTWARD", returnable: false, showRates: true },
  SALE_ON_APPROVAL: { label: "Sale on approval", help: "Customer keeps what suits them and returns the rest. Bill what they keep.", direction: "OUTWARD", returnable: true, showRates: true },
  REPAIR: { label: "Repair / service", help: "Sent for repair or warranty service and expected back.", direction: "OUTWARD", returnable: true, showRates: false },
  JOB_WORK: { label: "Job work", help: "Sent to a job worker for processing (cutting, assembly…) and expected back.", direction: "OUTWARD", returnable: true, showRates: false },
  STOCK_TRANSFER: { label: "Stock transfer", help: "Moved to another branch or godown of your business.", direction: "OUTWARD", returnable: false, showRates: false },
  DEMO: { label: "Demo / display", help: "For demonstration, display or an exhibition; expected back.", direction: "OUTWARD", returnable: true, showRates: false },
  SAMPLE: { label: "Sample", help: "Free or returnable sample for a customer.", direction: "OUTWARD", returnable: false, showRates: false },
  RETURN_TO_SUPPLIER: { label: "Return to supplier", help: "Faulty or extra goods sent back to the supplier.", direction: "OUTWARD", returnable: false, showRates: true },
  OTHER: { label: "Other", help: "Any other movement of goods.", direction: "OUTWARD", returnable: false, showRates: true },
};

export const CHALLAN_STATUS: Record<ChallanStatus, { label: string; tone: "success" | "warning" | "danger" | "info" | "neutral" }> = {
  ISSUED: { label: "Issued", tone: "info" },
  PARTIALLY_RETURNED: { label: "Part returned", tone: "warning" },
  RETURNED: { label: "Returned", tone: "neutral" },
  BILLED: { label: "Billed", tone: "success" },
  CANCELLED: { label: "Cancelled", tone: "danger" },
};
