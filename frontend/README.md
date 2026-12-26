# Devansh Electricals — Storefront & Admin

Next.js 16 frontend for the Devansh Electricals microservices backend. It is a separate app and is not part of the Maven build.

## Run

```bash
cd frontend
cp .env.example .env.local   # adjust API_GATEWAY_URL if the gateway isn't on :8080
npm install
npm run dev                  # http://localhost:3000
```

Production: `npm run build && npm start`.

**Backend needed:** Discovery Server, API Gateway (:8080) and the services you want to use.

**Before first use:**

- **Logo:** the supplied official logo is bundled at `public/images/devansh-logo.png`.
- **Verification emails:** start User Service with `APP_BASE_URL=http://localhost:3000`, so the link in the email opens this site instead of raw JSON.
- **First admin:** registration always creates a CUSTOMER. Promote one account in SQL:
  ```sql
  UPDATE users SET role='ADMIN', enabled=true, email_verified=true WHERE email='you@example.com';
  ```

## How it talks to the backend

The browser only calls this app's own route handlers. They forward to the API Gateway:

- `/api/auth/login`, `/api/auth/logout` and `/api/auth/session` manage the session cookies.
- `/api/bff/<gateway path>` attaches the access token and refreshes it on a 401.

Tokens are stored in HttpOnly cookies and are never visible to JavaScript. `src/proxy.ts` redirects signed-out users away from `/account`, `/cart`, `/checkout` and `/admin`; the backend still authorizes every request.

## Daily cash & sales

Administrators can use **Shop → Daily cash & sales** to review daily online and counter sales, credit billed, recorded receipts and refunds. The Payment Service and Inventory Service must both be running with the corresponding endpoints; Inventory Service creates the new cash-day and cash-movement tables on startup.

Enter and save opening cash, then record the counted closing cash and any difference note. The preceding day's counted closing is suggested but must be confirmed. Expected cash adds recorded cash bill and khata receipts, subtracts cash refunds and supplier payments, and includes manually entered other cash in/out. Do not enter a movement twice if it is already recorded in a bill, khata, supplier payment or return. Voiding a bill does not record a cash refund.

Online receipts are successful gateway captures, not bank settlements; mock payments are excluded. Pending refunds and unrecorded transactions are excluded. Online dates assume older payment timestamps used the Payment Service's current server timezone. Missing old payment amounts or modes and missing capture histories are flagged as incomplete rather than treated as zero. Reports for past dates can change if transactions are entered or corrected later.

Progress and known backend gaps are listed in `FRONTEND_PROGRESS.md`.
