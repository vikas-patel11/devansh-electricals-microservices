import { SITE } from "@/lib/site";
import { amountInWords, splitGst, stateName } from "@/lib/utils/gst";
import type { ShopSettings } from "@/types/api";
import { PURPOSES, type Challan } from "@/types/challan";

const inr = new Intl.NumberFormat("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
const money = (n: number) => inr.format(n);
const qty = (n: number) => (Number.isInteger(n) ? String(n) : n.toFixed(3).replace(/0+$/, "").replace(/\.$/, ""));

function esc(s: string | null | undefined): string {
  return (s ?? "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c] as string);
}

function fmtDate(iso: string): string {
  const [y, m, d] = iso.split("-");
  const mon = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"][Number(m) - 1];
  return `${d}-${mon}-${y}`;
}

export type ChallanCopy = "ORIGINAL" | "DUPLICATE" | "TRIPLICATE";
const COPY_LABEL: Record<ChallanCopy, string> = {
  ORIGINAL: "Original for recipient",
  DUPLICATE: "Duplicate for transporter",
  TRIPLICATE: "Triplicate for supplier",
};

const STYLE = `
  *{box-sizing:border-box}body{font:12px/1.4 system-ui,Segoe UI,Arial,sans-serif;color:#111;margin:0;padding:12px}
  .page{max-width:800px;margin:0 auto 16px;border:1px solid #111;padding:14px;page-break-after:always;position:relative}
  .page:last-of-type{page-break-after:auto}
  .top{display:flex;justify-content:space-between;font-size:11px}.copy{font-weight:600;border:1px solid #111;padding:1px 6px}
  h1{font-size:20px;margin:6px 0 0;text-align:center}.shop{text-align:center}.muted{color:#444}.small{font-size:11px}
  .title{text-align:center;font-weight:700;letter-spacing:.12em;margin:8px 0;font-size:14px;text-decoration:underline}
  .meta{display:flex;justify-content:space-between;gap:12px;margin:6px 0}.meta>div{flex:1}
  table{width:100%;border-collapse:collapse;margin-top:8px}th,td{border:1px solid #111;padding:4px 6px;vertical-align:top}
  th{font-size:11px;background:#f2f2f2;text-align:left}.n{text-align:right;white-space:nowrap}.c{text-align:center}
  tbody td{border-top:0;border-bottom:0}tbody tr:last-child td{border-bottom:1px solid #111}
  .filler td{height:28px}.tot td{font-weight:700;border-top:1px solid #111}
  .words{margin-top:6px}.note{margin-top:6px;font-size:11px;border:1px dashed #777;padding:4px 6px}
  .sign{display:flex;justify-content:space-between;margin-top:36px}.sign>div{width:45%;text-align:center;border-top:1px solid #111;padding-top:4px}
  .stamp{position:absolute;top:40%;left:50%;transform:translate(-50%,-50%) rotate(-18deg);font-size:48px;font-weight:800;color:rgba(185,28,28,.25);border:6px solid rgba(185,28,28,.25);padding:4px 18px}
  .noprint{text-align:center;margin:8px}@media print{body{padding:0}.noprint{display:none}.page{margin:0 auto}}
`;

function page(c: Challan, s: ShopSettings, copy: ChallanCopy): string {
  const lines = c.lines ?? [];
  const interState = Boolean(c.withGst && c.partyStateCode && s.stateCode && c.partyStateCode !== s.stateCode);
  const shopName = s.tradeName || s.legalName || SITE.name;
  const addr = [s.addressLine1, s.addressLine2, [s.city, s.pincode].filter(Boolean).join(" - "), s.state].filter(Boolean).map(esc).join(", ");
  const showRates = c.showRates;
  const showGst = c.withGst && showRates;

  const head = [
    `<th class="c" style="width:28px">#</th>`,
    `<th>Description of goods</th>`,
    `<th class="c">HSN</th>`,
    `<th class="n">Quantity</th>`,
    showRates ? `<th class="n">Rate</th><th class="c">per</th><th class="n">Amount</th>` : `<th class="c">per</th>`,
    showGst ? (interState ? `<th class="n">IGST</th>` : `<th class="n">CGST</th><th class="n">SGST</th>`) : "",
  ].join("");

  const rows = lines
    .map((l, i) => {
      const sp = splitGst(l.gstAmount, interState);
      return `<tr><td class="c">${i + 1}</td><td>${esc(l.description)}${l.sku ? `<div class="small muted">${esc(l.sku)}</div>` : ""}</td>
        <td class="c">${esc(l.hsnCode ?? "")}</td><td class="n">${qty(l.quantity)} ${esc(l.unit)}</td>
        ${showRates ? `<td class="n">${money(l.rate)}</td><td class="c">${esc(l.unit)}</td><td class="n">${money(l.amount)}</td>` : `<td class="c">${esc(l.unit)}</td>`}
        ${showGst ? (interState ? `<td class="n">${money(sp.igst)}<div class="small muted">${l.gstPercentage}%</div></td>` : `<td class="n">${money(sp.cgst)}<div class="small muted">${l.gstPercentage / 2}%</div></td><td class="n">${money(sp.sgst)}<div class="small muted">${l.gstPercentage / 2}%</div></td>`) : ""}</tr>`;
    })
    .join("");
  const cols = 4 + (showRates ? 3 : 1) + (showGst ? (interState ? 1 : 2) : 0);
  const filler = Array.from({ length: Math.max(0, 8 - lines.length) }, () => `<tr class="filler">${"<td></td>".repeat(cols)}</tr>`).join("");
  const totSp = splitGst(c.gstAmount, interState);
  const totals = `<tr class="tot"><td colspan="3" class="n">Total</td><td class="n">${qty(c.totalQuantity)}</td>
      ${showRates ? `<td></td><td></td><td class="n">${money(c.taxableAmount)}</td>` : `<td></td>`}
      ${showGst ? (interState ? `<td class="n">${money(totSp.igst)}</td>` : `<td class="n">${money(totSp.cgst)}</td><td class="n">${money(totSp.sgst)}</td>`) : ""}</tr>`;

  const party = `<b>${c.direction === "OUTWARD" ? "Consignee (Party)" : "Received from (Party)"}:</b> ${esc(c.partyName)}
      ${c.partyAddress ? `<br>${esc(c.partyAddress)}` : ""}${c.partyPhone ? `<br>Ph: ${esc(c.partyPhone)}` : ""}
      ${c.partyGstin ? `<br>GSTIN: ${esc(c.partyGstin)}` : ""}${c.partyStateCode ? `<br>State: ${esc(stateName(c.partyStateCode))} (${esc(c.partyStateCode)})` : ""}`;
  const transport = [
    c.referenceNumber && `Ref no: ${esc(c.referenceNumber)}`,
    c.vehicleNumber && `Vehicle: ${esc(c.vehicleNumber)}`,
    c.transporterName && `Transporter: ${esc(c.transporterName)}`,
    c.ewayBillNumber && `E-way bill: ${esc(c.ewayBillNumber)}`,
  ].filter(Boolean).join("<br>");

  return `<div class="page">
    ${c.status === "CANCELLED" ? `<div class="stamp">CANCELLED</div>` : ""}
    <div class="top"><span>Subject to ${esc(s.city || "local")} jurisdiction</span><span class="copy">${COPY_LABEL[copy]}</span></div>
    <div class="shop"><h1>${esc(shopName)}</h1>${addr ? `<div>${addr}</div>` : ""}
      ${s.phone || s.email ? `<div>${[s.phone, s.email].filter(Boolean).map(esc).join(" · ")}</div>` : ""}
      ${s.gstin ? `<div><b>GSTIN:</b> ${esc(s.gstin)}</div>` : ""}</div>
    <div class="title">DELIVERY CHALLAN${c.direction === "INWARD" ? " (INWARD)" : ""}</div>
    <div class="meta"><div><b>Challan No.</b> ${esc(c.challanNumber)}<br><b>Purpose:</b> ${esc(PURPOSES[c.purpose]?.label ?? c.purpose)}
        ${c.returnable ? `<br><b>Returnable</b>${c.expectedReturnDate ? ` by ${fmtDate(c.expectedReturnDate)}` : ""}` : `<br>Not returnable`}</div>
      <div style="text-align:right"><b>Dated</b> ${fmtDate(c.challanDate)}${transport ? `<br>${transport}` : ""}</div></div>
    <div class="meta"><div>${party}</div></div>
    <table><thead><tr>${head}</tr></thead><tbody>${rows}${filler}${totals}</tbody></table>
    ${showRates ? `<div class="words"><b>Amount${showGst ? " (incl. GST)" : ""}: ₹${money(c.totalAmount)}</b> &nbsp; <span class="small">${esc(amountInWords(c.totalAmount))}</span><span class="small" style="float:right">E. &amp; O. E.</span></div>` : ""}
    ${!showRates ? `<div class="small muted" style="margin-top:6px">Goods sent without sale${c.purpose === "REPAIR" || c.purpose === "JOB_WORK" ? " for " + esc(PURPOSES[c.purpose].label.toLowerCase()) : ""}. Not a tax invoice.</div>` : `<div class="small muted" style="margin-top:4px">This is a delivery challan, not a tax invoice.</div>`}
    ${c.notes ? `<div class="note">${esc(c.notes)}</div>` : ""}
    <div class="sign"><div>Received the above goods in good condition<br><span class="small muted">Receiver's signature &amp; date</span></div>
      <div>For ${esc(shopName)}<br><span class="small muted">Authorised signatory</span></div></div>
  </div>`;
}

/** Opens a print-ready delivery challan; prints one page per selected copy. */
export function printChallan(c: Challan, settings: ShopSettings | null | undefined, copies: ChallanCopy[] = ["ORIGINAL"]): boolean {
  const s = settings ?? ({} as ShopSettings);
  const w = window.open("", "_blank", "width=900,height=900");
  if (!w) return false;
  w.document.open();
  w.document.write(`<!doctype html><html><head><meta charset="utf-8"><title>${esc(c.challanNumber)}</title><style>${STYLE}</style></head><body>
    ${copies.map((cp) => page(c, s, cp)).join("")}
    <div class="noprint"><button onclick="window.print()">Print</button></div>
    <script>window.addEventListener('load',()=>setTimeout(()=>window.print(),250))</script></body></html>`);
  w.document.close();
  return true;
}
