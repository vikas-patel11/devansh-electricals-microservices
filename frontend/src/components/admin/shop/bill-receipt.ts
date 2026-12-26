import { SITE } from "@/lib/site";
import { amountInWords, splitGst, stateName } from "@/lib/utils/gst";
import type { OfflineSale, SaleLine, SaleReturn, ShopSettings } from "@/types/api";

const inr = new Intl.NumberFormat("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const money = (n: number) => inr.format(n);

function esc(s: string | null | undefined): string {
  return (s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c] as string);
}

const PAYMENT: Record<string, string> = { CASH: "Cash", UPI: "UPI", CARD: "Card", BANK_TRANSFER: "Bank transfer", CREDIT: "Credit (pay later)", ACCOUNT: "Adjusted in account" };

function fmtDate(iso: string): string {
  const [y, m, d] = iso.split("-");
  return `${d}-${m}-${y}`;
}

const STYLE = `
  *{box-sizing:border-box}body{font:12px/1.45 system-ui,Segoe UI,Arial,sans-serif;color:#111;max-width:800px;margin:16px auto;padding:0 12px}
  h1{font-size:18px;margin:0}.title{text-align:center;font-weight:700;font-size:14px;letter-spacing:.08em;border:1px solid #111;border-bottom:0;padding:4px}
  .box{border:1px solid #111}.row{display:flex}.row>div{flex:1;padding:8px}.row>div+div{border-left:1px solid #111}
  .muted{color:#555}.small{font-size:11px}table{width:100%;border-collapse:collapse}
  th,td{border:1px solid #111;padding:4px 5px;vertical-align:top}th{background:#f2f2f2;font-size:11px;text-align:left}
  .n{text-align:right;white-space:nowrap}.c{text-align:center}.tot td{font-weight:700}
  .stamp{border:2px solid #b91c1c;color:#b91c1c;text-align:center;font-weight:700;padding:6px;margin:8px 0}
  .warn{background:#fff7ed;border:1px solid #f59e0b;padding:6px;margin:8px 0;font-size:11px}
  .sign{height:60px}.noprint{text-align:center;margin:12px}
  @media print{body{margin:0;max-width:none}.noprint{display:none}}
`;

function shopBlock(s: ShopSettings): string {
  const name = s.legalName || SITE.name;
  const addr = [s.addressLine1, s.addressLine2, [s.city, s.pincode].filter(Boolean).join(" - "), s.state].filter(Boolean).map(esc).join(", ");
  return `<img src="${esc(`${window.location.origin}${SITE.logo}`)}" alt="" style="float:left;width:48px;height:44px;object-fit:contain;margin:0 8px 4px 0"><h1>${esc(name)}</h1>${s.tradeName ? `<div class="muted">${esc(s.tradeName)}</div>` : ""}
    ${addr ? `<div>${addr}</div>` : ""}
    ${s.phone || s.email ? `<div>${[s.phone, s.email].filter(Boolean).map(esc).join(" · ")}</div>` : ""}
    ${s.gstin ? `<div><b>GSTIN:</b> ${esc(s.gstin)} &nbsp; <b>State:</b> ${esc(stateName(s.stateCode))} (${esc(s.stateCode)})</div>` : ""}`;
}

/** Line table + HSN summary for invoice lines or credit-note lines (amounts given as positive numbers). */
function linesAndTax(lines: SaleLine[], interState: boolean): { table: string; taxable: number; gst: number; total: number } {
  let taxable = 0;
  let gst = 0;
  let total = 0;
  const hsn = new Map<string, { hsn: string; rate: number; taxable: number; gst: number }>();
  const rows = lines
    .map((l, i) => {
      const qty = Math.abs(l.quantity);
      const t = Math.abs(l.taxableAmount);
      const g = Math.abs(l.gstAmount);
      const tt = Math.abs(l.totalAmount);
      taxable += t;
      gst += g;
      total += tt;
      const key = `${l.hsnCode ?? "-"}|${l.gstPercentage}`;
      const h = hsn.get(key) ?? { hsn: l.hsnCode ?? "-", rate: l.gstPercentage, taxable: 0, gst: 0 };
      h.taxable += t;
      h.gst += g;
      hsn.set(key, h);
      const sp = splitGst(g, interState);
      const taxCells = interState
        ? `<td class="n">${l.gstPercentage}%</td><td class="n">${money(sp.igst)}</td>`
        : `<td class="n">${l.gstPercentage / 2}%</td><td class="n">${money(sp.cgst)}</td><td class="n">${money(sp.sgst)}</td>`;
      return `<tr><td class="c">${i + 1}</td><td>${esc([l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku)}<div class="small muted">${esc([l.brandName, l.sku].filter(Boolean).join(" · "))}</div></td>
        <td class="c">${esc(l.hsnCode ?? "")}</td><td class="n">${qty}</td><td class="n">${money(t / qty)}</td><td class="n">${money(t)}</td>${taxCells}<td class="n">${money(tt)}</td></tr>`;
    })
    .join("");
  const taxHead = interState ? `<th class="n">IGST %</th><th class="n">IGST</th>` : `<th class="n">CGST %</th><th class="n">CGST</th><th class="n">SGST</th>`;
  const totSplit = splitGst(gst, interState);
  const taxTotals = interState
    ? `<td></td><td class="n">${money(totSplit.igst)}</td>`
    : `<td></td><td class="n">${money(totSplit.cgst)}</td><td class="n">${money(totSplit.sgst)}</td>`;
  const hsnRows = [...hsn.values()]
    .map((h) => {
      const sp = splitGst(h.gst, interState);
      return interState
        ? `<tr><td>${esc(h.hsn)}</td><td class="n">${money(h.taxable)}</td><td class="n">${h.rate}%</td><td class="n">${money(sp.igst)}</td><td class="n">${money(h.gst)}</td></tr>`
        : `<tr><td>${esc(h.hsn)}</td><td class="n">${money(h.taxable)}</td><td class="n">${h.rate / 2}%</td><td class="n">${money(sp.cgst)}</td><td class="n">${h.rate / 2}%</td><td class="n">${money(sp.sgst)}</td><td class="n">${money(h.gst)}</td></tr>`;
    })
    .join("");
  const hsnHead = interState
    ? `<tr><th>HSN</th><th class="n">Taxable value</th><th class="n">IGST rate</th><th class="n">IGST</th><th class="n">Total tax</th></tr>`
    : `<tr><th>HSN</th><th class="n">Taxable value</th><th class="n">CGST rate</th><th class="n">CGST</th><th class="n">SGST rate</th><th class="n">SGST</th><th class="n">Total tax</th></tr>`;
  const table = `
    <table><thead><tr><th class="c">#</th><th>Item</th><th class="c">HSN</th><th class="n">Qty</th><th class="n">Rate</th><th class="n">Taxable</th>${taxHead}<th class="n">Amount</th></tr></thead>
    <tbody>${rows}<tr class="tot"><td colspan="5">Total</td><td class="n">${money(taxable)}</td>${taxTotals}<td class="n">${money(total)}</td></tr></tbody></table>
    <table style="margin-top:8px"><thead>${hsnHead}</thead><tbody>${hsnRows}</tbody></table>`;
  return { table, taxable, gst, total };
}

/** Plain item table for bills made without GST. */
function plainLines(lines: SaleLine[]): { table: string; total: number } {
  let total = 0;
  const rows = lines
    .map((l, i) => {
      const qty = Math.abs(l.quantity);
      const tt = Math.abs(l.totalAmount);
      total += tt;
      return `<tr><td class="c">${i + 1}</td><td>${esc([l.productName, l.variantLabel].filter(Boolean).join(" · ") || l.sku)}<div class="small muted">${esc([l.brandName, l.sku].filter(Boolean).join(" · "))}</div></td>
        <td class="n">${qty}</td><td class="n">${money(tt / qty)}</td><td class="n">${money(tt)}</td></tr>`;
    })
    .join("");
  const table = `<table><thead><tr><th class="c">#</th><th>Item</th><th class="n">Qty</th><th class="n">Rate</th><th class="n">Amount</th></tr></thead>
    <tbody>${rows}<tr class="tot"><td colspan="4">Total</td><td class="n">${money(total)}</td></tr></tbody></table>`;
  return { table, total };
}

function partyBlock(label: string, bill: OfflineSale): string {
  const pos = bill.placeOfSupply;
  return `<div><b>${label}</b><br>${esc(bill.customerName || "Walk-in customer")}
    ${bill.customerPhone ? `<br>${esc(bill.customerPhone)}` : ""}
    ${bill.customerGstin ? `<br><b>GSTIN:</b> ${esc(bill.customerGstin)}` : ""}
    ${pos ? `<br><b>Place of supply:</b> ${esc(stateName(pos))} (${esc(pos)})` : ""}</div>`;
}

function footer(s: ShopSettings, name: string): string {
  const bank = [s.bankName && `Bank: ${esc(s.bankName)}`, s.bankAccountNumber && `A/c: ${esc(s.bankAccountNumber)}`, s.bankIfsc && `IFSC: ${esc(s.bankIfsc)}`, s.upiId && `UPI: ${esc(s.upiId)}`]
    .filter(Boolean)
    .join(" · ");
  return `<div class="row box" style="border-top:0">
      <div class="small">${bank ? `${bank}<br>` : ""}${s.invoiceTerms ? esc(s.invoiceTerms).replace(/\n/g, "<br>") : "Goods once sold will be exchanged/returned only as per shop policy."}</div>
      <div class="c small">For ${esc(name)}<div class="sign"></div>Authorised signatory</div>
    </div>`;
}

function open(html: string, title: string): boolean {
  const w = window.open("", "_blank", "width=900,height=900");
  if (!w) return false;
  w.document.open();
  w.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>${esc(title)}</title><style>${STYLE}</style></head><body>${html}
    <div class="noprint"><button onclick="window.print()">Print</button></div>
    <script>window.addEventListener('load',()=>setTimeout(()=>window.print(),250))</script></body></html>`);
  w.document.close();
  return true;
}

/** GST tax invoice for a counter bill, as issued (returns are listed, not deducted, as they have their own credit notes). */
export function printBill(bill: OfflineSale, settings?: ShopSettings | null): boolean {
  const s = settings ?? ({} as ShopSettings);
  const gstBill = bill.withGst !== false;
  const interState = Boolean(bill.interState);
  const lines = (bill.lines ?? []).filter((l) => !l.reversal);
  const { table, total } = gstBill ? linesAndTax(lines, interState) : plainLines(lines);
  const name = s.legalName || SITE.name;
  const due = Math.max(0, total - (bill.amountPaid ?? total));
  const html = `
    ${gstBill && !s.gstin ? `<div class="warn noprint">The shop's GSTIN isn't set yet. Add it under Shop & GST details to print a valid tax invoice.</div>` : ""}
    <div class="title">${!gstBill ? "BILL" : s.gstin ? "TAX INVOICE" : "BILL OF SUPPLY"}</div>
    <div class="box"><div class="row"><div>${shopBlock(s)}</div>
      <div><b>Invoice no:</b> ${esc(bill.billNumber)}<br><b>Date:</b> ${fmtDate(bill.saleDate)}<br><b>Payment:</b> ${esc(PAYMENT[bill.paymentMode] ?? bill.paymentMode)}
      ${bill.paymentMode === "CREDIT" ? `<br><b>Paid:</b> ₹${money(bill.amountPaid)} · <b>Due:</b> ₹${money(due)}` : ""}</div></div>
      <div class="row" style="border-top:1px solid #111">${partyBlock("Bill to", bill)}<div class="small muted">${!gstBill ? "Bill without GST" : interState ? "Inter-state supply: IGST" : "Intra-state supply: CGST + SGST"}${bill.note ? `<br>Note: ${esc(bill.note)}` : ""}</div></div>
    </div>
    ${bill.status === "VOIDED" ? `<div class="stamp">CANCELLED — ${esc(bill.voidReason)}</div>` : ""}
    ${table}
    <div class="box" style="border-top:0;padding:8px"><b>Grand total: ₹${money(total)}</b><br><span class="small">${esc(amountInWords(total))}</span>
      ${(bill.returns ?? []).length ? `<br><span class="small muted">Returns against this invoice: ${(bill.returns ?? []).map((r) => `${esc(r.returnNumber)} (₹${money(r.totalAmount)})`).join(", ")}</span>` : ""}</div>
    ${footer(s, name)}`;
  return open(html, bill.billNumber);
}

/** Credit note for items returned from a bill. */
export function printCreditNote(bill: OfflineSale, ret: SaleReturn, settings?: ShopSettings | null): boolean {
  const s = settings ?? ({} as ShopSettings);
  const gstBill = bill.withGst !== false;
  const interState = Boolean(bill.interState);
  const { table, total } = gstBill ? linesAndTax(ret.lines, interState) : plainLines(ret.lines);
  const name = s.legalName || SITE.name;
  const html = `
    <div class="title">${gstBill ? "CREDIT NOTE" : "RETURN NOTE"}</div>
    <div class="box"><div class="row"><div>${shopBlock(s)}</div>
      <div><b>Credit note no:</b> ${esc(ret.returnNumber)}<br><b>Date:</b> ${fmtDate(ret.returnDate)}<br><b>Against invoice:</b> ${esc(bill.billNumber)} dated ${fmtDate(bill.saleDate)}
      <br><b>Refund:</b> ${esc(PAYMENT[ret.refundMode] ?? ret.refundMode)}${ret.reason ? `<br><b>Reason:</b> ${esc(ret.reason)}` : ""}</div></div>
      <div class="row" style="border-top:1px solid #111">${partyBlock("Customer", bill)}<div></div></div>
    </div>
    ${table}
    <div class="box" style="border-top:0;padding:8px"><b>Credit value: ₹${money(total)}</b><br><span class="small">${esc(amountInWords(total))}</span></div>
    ${footer(s, name)}`;
  return open(html, ret.returnNumber);
}
