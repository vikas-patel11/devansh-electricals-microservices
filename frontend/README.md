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

- **Logo:** place the official logo at `public/images/devansh-logo.png`. Until then, the header shows the brand name as plain text.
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

Progress and known backend gaps are listed in `FRONTEND_PROGRESS.md`.
