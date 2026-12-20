# Frontend progress — Devansh Electricals

Next.js 16.4 (App Router, Cache Components) · TypeScript strict · Tailwind v4 · shadcn/ui (Base UI) · TanStack Query · React Hook Form + Zod · Zustand available (no global client store was needed — server state lives in TanStack Query).

## Status
| Phase | Status |
|---|---|
| 1. Project creation & backend analysis | ✅ |
| 2. Design system & shared components | ✅ |
| 3. Storefront (home, catalogue, product, auth, profile) | ✅ |
| 4. Cart, addresses, checkout, orders, tracking | ✅ |
| 5. Admin dashboard | ✅ |
| 6. Integration & refinement | ✅ build/lint/runtime smoke-tested · ⏳ end-to-end against a live backend not yet run |

**Verification:** `npm run build` ✅ (38 routes) · `npm run lint` ✅ 0 errors, 0 warnings · `tsc --noEmit` ✅ · production server smoke test ✅ (pages render error states with backend down, private routes redirect to login, BFF blocks `/internal/**` and token endpoints, gateway outage → 503 JSON).

## Pages
**Storefront:** `/` · `/products` (search, category/brand filters, sort, pagination) · `/products/[id]/[slug]` (gallery, variant picker → live price/SKU/stock, specs, options comparison table, related) · `/categories` · `/cart` · `/checkout`
**Auth:** `/login` · `/register` · `/verify-email` · `/forgot-password` · `/reset-password`
**Account:** `/account` (profile) · `/account/addresses` · `/account/orders` · `/account/orders/[id]` (live saga status, GST breakdown, payment, shipment timeline, cancel, Razorpay pay button) · `/account/security` · `/account/notifications`
**Admin** (ADMIN; SELLER sees products, inventory, shipments, settings): dashboard · products & variants (+ stock per variant) · categories · brands · inventory · orders (+ detail: cancel, payment reconcile/refund, dispatch/tracking) · payments · shipments · customers (suspend/re-enable) · notifications (retry) · settings

## Backend APIs integrated
Auth: login, logout, refresh (BFF), register, verify-email, resend-verification, forgot/reset password · Users: profile get/update, change-password, addresses CRUD + default, admin users list/enable/disable · Product: search, detail, related, variant, categories, brands, admin CRUD for categories/brands/products/variants · Inventory: by variant, low-stock, stock-in, adjust · Cart: get/add/update/remove/clear · Order: checkout (Idempotency-Key), list, get, cancel, admin list/get/cancel · Payment: by order, admin get/reconcile/refund · Shipping: by order, admin list/dispatch/status · Notification: mine, admin list/retry.
(Product compare endpoint exists in `endpoints.ts`; the product page compares variants from the detail payload instead, which needs no extra call.)

## Backend changes made for the frontend
- API Gateway `application.yaml`: `/api/inventory/*` added to public paths (stock visible before login; `/api/inventory/admin/**` stays protected). **Rebuild/restart the gateway** to apply.
- Config only (no code): run User Service with `APP_BASE_URL=http://localhost:3000` so verification links open the storefront.

## Missing backend capabilities (deliberately not faked)
- Product search: no **price or attribute filters**.
- No **best-sellers / featured flag / promotions** → home shows newest products, no offer banners.
- No admin **list including inactive** products, categories or brands; product detail returns **active variants only**.
- No **inventory list-all** (lookup by variant id + low-stock report only).
- No **payments list** (lookup by order id).
- No **variant-level images**; no **per-seller ownership** (a SELLER can edit any product).
- No **stats/analytics** endpoint → dashboard counts come from list `totalElements`.

## Remaining / to verify
- Official logo file: place at `public/images/devansh-logo.png` (header/footer currently show the brand name in type).
- End-to-end run with Postgres + Redis + Kafka + all services up (register → verify → cart → checkout → saga → dispatch → delivered), and a visual QA pass in a real browser.
- Razorpay flow untested (needs sandbox keys on both Payment Service and `NEXT_PUBLIC_RAZORPAY_KEY_ID`).
- Footer has no contact phone/email/address — real details need to be supplied (none were invented).
