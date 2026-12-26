# Devansh Electricals — Implementation Progress

Tracks the master implementation prompt across all 12 modules. Updated as work proceeds so a new session can resume without repeating completed work.

**Last updated:** Phase 1 complete. Starting Phase 3 (Phase 2 folded into each service's own config as it's built — see note below).

---

## Phase status

| Phase | Scope | Status |
|---|---|---|
| 1 | Foundation fixes (User Service audit items, API Gateway) | ✅ Done |
| 2 | Infrastructure configuration (connection properties only, no Docker) | ✅ Folded into each phase (no separate step needed) |
| 3 | Inventory Service | ✅ Done |
| 4 | Cart Service | ✅ Done |
| 5 | Order Service (Saga/Outbox/Inbox) | ✅ Done |
| 6 | Payment Service | ✅ Done (compiles) |
| 7 | Shipping Service | ⏳ Pending |
| 8 | Notification Service | ⏳ Pending |
| 9 | Integration verification | ⏳ Pending |
| 10 | Rental Service (gala/shop rentals) | ✅ Done (compiles, billing flow tests pass on H2) |

---

## Phase 1 — Foundation fixes

### User Service audit fixes — all done
- [x] 1. Hardcoded JWT secret → `${JWT_SECRET:default}`
- [x] 2. Hardcoded DB password → `${DB_USERNAME:}` / `${DB_PASSWORD:}`
- [x] 3. Hardcoded Gmail app password → `${MAIL_USERNAME:}` / `${MAIL_PASSWORD:}` (unset by default locally — email send fails closed with a log warning, never blocks the caller; see `EmailServiceImpl`)
- [x] 4. Missing access-token revocation on logout → `TokenBlacklistService` (Devansh Common, `@ConditionalOnClass(RedisConnectionFactory.class)`, SHA-256 hash of the token as the Redis key, TTL = remaining token lifetime). Wired into both `StatelessJwtAuthenticationFilter` (shared, resource services) and User Service's own `JwtAuthenticationFilter`. `AuthController.logout` now extracts the caller's current Bearer token and passes it through.
- [x] 5. Hardcoded refresh-token expiry (`plusDays(7)`) → reads `${jwt.refresh-token-expiration}` via `@Value`
- [x] 6. `@Data` on `User` JPA entity → `@Getter/@Setter` (matches Product Service's existing pattern)
- [x] 7. `AuthServiceImpl` incorrectly implementing `EmailService` → fixed: `verifyEmail`/`resendVerificationEmail` moved onto `AuthService` itself; `EmailService` now correctly names the mail-sending contract (`sendVerificationEmail`/`sendWelcomeEmail`/`sendPasswordResetEmail`), implemented by `EmailServiceImpl`
- [x] 8. Fragile email/mobile identifier detection (`contains("@")`) → `UserRepository.findByEmailOrMobile(id, id)`, one query
- [x] 9. `show-sql: true` + Hibernate bind `TRACE` logging → removed from main `application.yaml`, moved to new `application-dev.yaml` (activate with `SPRING_PROFILES_ACTIVE=dev`)
- [x] 10. Unused Spring Data auditing imports on `User` → removed, along with the now-pointless `@EntityListeners(AuditingEntityListener.class)`

### Additional Phase 1 items — all done
- [x] Forgot password / reset password — `AuthService.forgotPassword`/`resetPassword`, 6-digit OTP in Redis (`otp:reset-password:{email}`, 10 min TTL), enumeration-safe response, resets revoke all refresh tokens
- [x] Account activation/deactivation (admin) — new `accountDisabled` flag on `User`, `AdminUserController` (`PATCH /api/admin/users/{id}/disable|enable`), enforced in `JwtAuthenticationFilter` via `UserDetails.isAccountNonLocked()` (this filter previously claimed to catch disabled accounts but never actually checked `isEnabled()`/`isAccountNonLocked()` on the loaded `UserDetails` — fixed as part of this)
- [x] Address CRUD + default-address management — `Address` entity (User Service owns it), `AddressController` under `/api/users/addresses`, auto-promotes a new default when none exists or the default is deleted
- [x] Admin user management — `AdminUserController`: paged list, get-by-id, disable/enable (disable also revokes all that user's refresh tokens immediately)
- [x] Controllers depend on service interfaces, not impl classes — `ProductController`→`ProductService` (interface populated with the full method set, including a new `getVariant(id)` used by other services' REST calls), `AuthController`→`AuthService`, `UserController`→`UserService`
- [x] API Gateway — Eureka client, `spring-cloud-starter-circuitbreaker-reactor-resilience4j`, explicit `lb://` routes for all 8 business services (+ `/api/admin/users/**`→User Service), reactive `JwtValidationGlobalFilter` (verifies the same JWTs as every service, injects `X-User-Id`/`X-User-Email`/`X-User-Role` downstream, enforces `admin-paths` role check), `CorrelationIdGlobalFilter`, `GlobalErrorWebExceptionHandler` (reuses Devansh Common's `ApiResponse`/`ApiError` POJOs for a consistent JSON shape on routing failures), global CORS, per-route circuit breakers with a `FallbackController` returning 503 JSON, connect/response timeouts

**Known Gateway limitation (documented, not a blocker):** the gateway's JWT filter does not check the Redis token blacklist (would need a reactive Redis client wired in separately) — it checks signature, expiry, and role only. A blacklisted-but-unexpired token is still caught by the downstream service's own filter, consistent with "gateway is not the only security boundary."

**New service app names to use consistently in later phases** (so Gateway's `lb://` routes resolve): `CART-SERVICE`, `ORDER-SERVICE`, `INVENTORY-SERVICE`, `PAYMENT-SERVICE`, `SHIPPING-SERVICE`, `NOTIFICATION-SERVICE`.

---

## Notes / decisions log

- No git repository exists at the project root — commits are not used; file edits are made directly.
- Access-token blacklist uses SHA-256 hash of the raw token as the Redis key (never stores raw JWTs), TTL = remaining time to the token's own expiry. `TokenBlacklistService` lives in Devansh Common, gated by `@ConditionalOnProperty(devansh.security.jwt-filter.enabled=true)` + `@ConditionalOnClass(RedisConnectionFactory)`, and no-ops (fails open, logs a warning) if `StringRedisTemplate` isn't actually present at runtime — so services without Redis configured are unaffected.
- API Gateway is reactive (WebFlux) — it cannot reuse Devansh Common's servlet-based `StatelessJwtAuthenticationFilter`. A separate lightweight reactive JWT filter is written directly in the Gateway module using the same JJWT library and the same `jwt.secret` property, so both layers independently verify the same tokens (defense in depth, per requirement).
- Per the master prompt: no JUnit, CI/CD, Docker, deployment, Prometheus/Grafana/OpenTelemetry work in this phase.

## Kafka Contract — event catalog (extended during Phase 3)

One topic per event type (constants in `AppConstants`), each carrying exactly one event record — no shared/mixed-type topics, so every consumer's `ObjectMapper.readValue(payload, ConcreteType.class)` is unambiguous without needing Kafka message type headers (every producer sets `spring.json.add.type.headers: false`). Every event record has `eventId` (UUID, what inbox/idempotency tables dedupe on), `occurredAt`, and `correlationId`, plus a static `.of(...)` factory that fills those in.

`ProductCatalogEvent` (existing, now carries `eventId`+`correlationId` too) → `product-catalog-events`. New records, not yet produced/consumed by anything (added now so later phases don't need contract changes): `OrderCreatedEvent`, `StockReservationRequestedEvent`, `StockReservedEvent`, `StockReservationFailedEvent`, `StockReleaseRequestedEvent`, `StockReleasedEvent`, `PaymentInitiatedEvent`, `PaymentSucceededEvent`, `PaymentFailedEvent`, `RefundRequestedEvent`, `RefundCompletedEvent`, `OrderConfirmedEvent`, `OrderCancelledEvent`, `ShipmentCreatedEvent`, `ShipmentDispatchedEvent`, `ShipmentDeliveredEvent`, `NotificationRequestedEvent`. `OrderLineItem` is a shared value object (not an event) carried inside order/reservation events.

**Already wired in Phase 3** (Inventory Service is both a `product-catalog-events` consumer and the first saga participant):
- Consumes `product-catalog-events` → creates/updates an `InventoryItem` row (zero stock) per variant, deactivates on `PRODUCT_VARIANT_DEACTIVATED`.
- Consumes `stock-reservation-requested-events` → atomic all-or-nothing reservation across every line of the order → publishes `stock-reserved-events` or `stock-reservation-failed-events`.
- Consumes `stock-release-requested-events` → releases a previously reserved order's stock → publishes `stock-released-events`.
- Consumes `order-confirmed-events` → permanently deducts a previously reserved order's stock.
- **Not yet wired by anything else** — Order Service (Phase 5) is what will actually produce `OrderCreatedEvent`/`StockReservationRequestedEvent`/etc. and consume Inventory's/Payment's outputs. Until then these topics simply have no producer.

## Phase 3 — Inventory Service: what was built

- `InventoryItem` entity (one row per `variantId`): `availableQuantity`, `reservedQuantity`, `lowStockThreshold`, `active`, `@Version` (secondary defense only — see below).
- **Atomic, race-safe reservation**: `InventoryItemRepository.reserve/release/confirmDeduction/addStock/removeStock` are all single `UPDATE ... WHERE <qty check>` statements (not read-then-write), each `@Modifying(clearAutomatically = true, flushAutomatically = true)` so a later read in the same transaction never sees stale pre-update data. This is the actual concurrency guarantee — two simultaneous checkouts for the last unit of a variant cannot both succeed; the `@Version` column is a secondary defense for plain entity saves elsewhere, not relied on here (bulk JPQL UPDATEs don't bump it).
- **All-or-nothing multi-line reservation**: `InventoryServiceImpl.reserveForOrder` attempts every line, and if any fails, throws `StockReservationException` — this rolls back the whole `@Transactional` method, including the lines that *did* succeed moments earlier in the same uncommitted transaction. No manual compensation code needed.
- **Idempotent Kafka consumption**: `ProcessedEvent` entity (unique constraint on `event_id`) + `IdempotencyGuard.tryMark(eventId, type)`, called first thing in every listener; a redelivered event is a silent no-op. This is a basic inbox, not a full saga framework — no Dead Letter Topic or retry-with-backoff wiring yet (noted as a gap, not a blocker, for this phase's scope).
- `StockMovement` — append-only audit trail of every quantity change; `releaseReservation`/`confirmReservation` look up what was actually reserved for an `orderId` from this table (rather than trusting whatever the caller currently claims), and are themselves idempotent per `orderId` via an "already resolved" check against the same table.
- REST: `GET /api/inventory/{variantId}` (public — called service-to-service), `GET /api/inventory/admin/low-stock`, `POST /api/inventory/admin/stock-in`, `POST /api/inventory/admin/adjust` (ADMIN only).
- Security: shared `StatelessJwtAuthenticationFilter` from Devansh Common (`devansh.security.jwt-filter.enabled=true`), same pattern as Product Service.
- Port **8085**. Consumer group id: `inventory-service`.

## Service ports (finalized)
Discovery 8761 · Gateway 8080 · User 8081 · Product 8082 · Cart 8083 · Order 8084 · Inventory 8085 · Payment 8086 · Shipping 8087 · Notification 8088 · Rental 8089

## Phase 4 — Cart Service: what was built

- Redis is the **only** store (no JPA/Postgres) — key `cart:{customerId}`, value is the whole `Cart` object (JSON via `GenericJackson2JsonRedisSerializer` with polymorphic typing, same pattern as Product Service's cache config, since here Redis has no DB behind it to fall back to). TTL 30 days, refreshed on every write.
- `ProductServiceClient` (WebClient) calls Product Service's `GET /api/products/variants/{id}` (the endpoint added in Phase 1) on **every** add and **every** cart read — never trusts a cached price for money math. Returns a tri-state `VariantLookupResult` (FOUND / NOT_FOUND / UNAVAILABLE) so a confirmed-gone variant is dropped from the cart, but a transient Product Service outage does not wipe anyone's cart — the line is kept, shown with its last-known cached price, and flagged `priceVerified: false`.
- `GET /api/cart` re-validates and re-prices every line on every call, persists any drops, and reports them back as `removedUnavailableItems`.
- Customer identity comes only from the JWT's `userId` claim (set as a request attribute by the shared filter) — never from a path/query parameter — so one customer can never address another's cart.
- Redis being down is **not** caught/swallowed anywhere in the cart path — it surfaces as a real 500 via Common's `GlobalExceptionHandler`, per the requirement that a Redis outage must be a visible error, not a silently-empty cart.
- Security: shared `StatelessJwtAuthenticationFilter`; every `/api/cart/**` route requires authentication (nothing is public).
- Port **8083**.

**Known gap:** Inventory Service has no Redis dependency, so it doesn't get a `TokenBlacklistService` bean — a token blacklisted via logout is still accepted by Inventory's own filter until it naturally expires. Low-impact (Inventory has no customer-facing write endpoints a stolen-but-logged-out token could meaningfully abuse beyond what ADMIN-gated routes already require), not fixed in this phase.

## Catalog model extended (done alongside Phase 5, needed for GST calc)

Product Service's `ProductVariant` gained `discountPrice`, `gstPercentage` (default 18.00%), `size`, `color`, `weight` — the attributes section 4 of the master prompt asks for that the original entity didn't have. Additive/nullable columns, `ddl-auto: update` handles it. `ProductVariantResponse` now also exposes `effectivePrice` (= discountPrice if set, else price). Cart Service and Order Service's price lookups both switched from the raw `price` field to `effectiveUnitPrice()`. **Not updated:** the Postman collection's example request bodies for create/update variant (cosmetic only, not code).

`OrderStatus` (Devansh Common) was replaced with the richer state machine the master prompt specifies (`PENDING → STOCK_RESERVATION_PENDING → STOCK_RESERVED → PAYMENT_PENDING → PAYMENT_PROCESSING → CONFIRMED → COMPLETED`, plus terminal failure branches `STOCK_REJECTED`/`PAYMENT_FAILED`/`CANCELLED`). Confirmed via grep that nothing else referenced the old enum values before changing it.

## Phase 5 — Order Service: what was built

**Checkout** (`POST /api/orders/checkout`, optional `Idempotency-Key` header):
1. Idempotency check first (`IdempotencyKey` table, unique on key+userId) — a repeated key returns the existing order instead of creating a second one.
2. Calls Cart Service's `GET /api/cart` (forwarding the caller's own Bearer token — Cart Service decides whose cart it is, Order Service never passes a customer id as a parameter) to get the line items.
3. For **every** line, calls Product Service directly for the current price/GST/active-status — never trusts Cart's cached price for the money on the invoice. Inactive/missing variant → the whole checkout is rejected.
4. Calls User Service's address endpoint (again forwarding the token) for the shipping/billing address, and **copies its fields into an embedded `AddressSnapshot`** on the Order — a later edit to that saved address, or its deletion, can never change what a past order shows.
5. Persists `Order` (status `PENDING` → `STOCK_RESERVATION_PENDING`) + its `OrderItem` snapshots + two outbox rows (`OrderCreatedEvent`, `StockReservationRequestedEvent`) — all in the one local transaction that also wrote the idempotency-key record.
6. Clears the cart **after** that transaction commits (`TransactionSynchronizationManager.afterCommit`, same idiom Product Service already used for its own Kafka publish) — a failed checkout must never empty the cart.

**Transactional Outbox**: `OutboxEvent` rows are written in the same transaction as the business change that caused them (`OutboxService.enqueue`, called from both `OrderServiceImpl` and `OrderSagaServiceImpl`). A separate `OutboxPublisher` (`@Scheduled(fixedDelay=2000)`) polls PENDING rows and hands each to `OutboxEventSender`, whose `send()` is `@Transactional` — **deliberately a different bean than the poller**, because a `@Transactional` method called via `this.` from the same class silently skips the proxy (classic Spring self-invocation bug — caught and fixed during this build, not shipped). A row that fails past `MAX_ATTEMPTS=10` is marked `FAILED` instead of retried forever (a basic dead-row marker, not a full Dead Letter Topic).

**Inbox / idempotent consumption**: same `ProcessedEvent` pattern as Inventory Service, one listener per topic (`StockReservedEventListener`, `StockReservationFailedEventListener`, `StockReleasedEventListener`, `PaymentSucceededEventListener`, `PaymentFailedEventListener`), each just deserializing its own event type and delegating to `OrderSagaServiceImpl` — never exposed via REST, kept separate from the customer-facing `OrderService`.

**State machine** (`OrderStateMachine`): an explicit allow-list of valid transitions; every status change in the saga goes through `requireValidOrNoop`, which treats "already in that state" as a harmless no-op (so a redelivered event can't double-process) but throws on a genuinely invalid jump. **Bug caught and fixed while building this**: the first version didn't allow `PAYMENT_PENDING → CONFIRMED` directly, which is exactly the transition `handlePaymentSucceeded` performs (there's no `PaymentInitiatedEvent` listener yet to pass through `PAYMENT_PROCESSING` first — that arrives with Payment Service in Phase 6) — would have thrown `ConflictException` on every successful payment. Fixed by widening the allowed-transition table; `PAYMENT_PROCESSING` stays defined for when that listener exists.

**Cancellation** (`POST /api/orders/{id}/cancel`): allowed from any non-terminal, non-`CONFIRMED`-onward-excluded state per the table (PENDING through CONFIRMED); always enqueues `StockReleaseRequestedEvent` unconditionally — releasing stock that was never reserved is already a safe no-op on Inventory's side. Idempotent on repeated calls (`CANCELLATION_PENDING`/`CANCELLED` → returns the current state rather than re-enqueueing).

**Saga, end to end**: `checkout` → `STOCK_RESERVATION_REQUESTED` → Inventory → `STOCK_RESERVED`/`STOCK_RESERVATION_FAILED` → (on success) `PAYMENT_REQUESTED` → *(Payment Service, Phase 6)* → `PAYMENT_SUCCEEDED`/`PAYMENT_FAILED` → `ORDER_CONFIRMED` (consumed by Inventory to permanently deduct the reservation) or `STOCK_RELEASE_REQUESTED` (compensating). Every customer-visible terminal/near-terminal transition also enqueues a `NotificationRequestedEvent` (`recipientEmail` left null on purpose — Notification Service, Phase 8, resolves the current email from `userId` itself rather than Order Service carrying a copy that could go stale).

Port **8084**, app name `ORDER-SERVICE`, consumer group `order-service`. Its own outbound Kafka producer uses `StringSerializer` for the value (not `JsonSerializer`) because the outbox already hands it a pre-serialized JSON string.

## Phase 6 — Payment Service: what was built

- JPA/Postgres enabled (was commented out in the skeleton) — `Payment`, `PaymentHistory` (audit trail of every status change + its source: INITIATION/WEBHOOK/RECONCILIATION/REFUND), `Refund`, `ProcessedEvent` (Kafka inbox), `ProcessedWebhook` (webhook dedup by provider event id).
- `PaymentStatus` (Common) extended to INITIATED/PENDING/SUCCESS/FAILED/UNKNOWN/REFUND_PENDING/REFUNDED (grepped first — unused elsewhere).
- **Provider abstraction** `PaymentGatewayProvider` (initiate / verifySignature / parseWebhook / checkStatus / refund):
  - `MockPaymentProvider` — **active by default** (`payment.provider=mock`, since no Razorpay credentials exist here). No network, no money; completes synchronously. `PAYMENT_MOCK_ALWAYS_SUCCEED=false` exercises the failure path end to end.
  - `RazorpayPaymentProvider` — plain REST via WebClient (no SDK dependency), HMAC-SHA256 webhook signature verification with constant-time compare. **Not exercised against a live account** — needs `PAYMENT_PROVIDER=razorpay`, `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, and the dashboard webhook pointed at `POST /api/payments/webhook`.
- **Never assumes timeout = failure**: provider timeouts map to `UNKNOWN`, which publishes nothing — the order stays `PAYMENT_PENDING` with stock still reserved until `POST /api/payments/admin/{id}/reconcile` asks the provider for the real outcome.
- **Out-of-order/duplicate safety**: terminal statuses are never overwritten (a late "failed" can't flip a "captured"); duplicate webhooks are acknowledged with 200 and ignored; one payment per order (a re-sent `PaymentRequestedEvent` can't charge twice).
- Events are published **after commit** (lighter pattern than Order Service's outbox — documented trade-off in `PaymentEventPublisher`).
- Refunds: admin `POST /api/payments/admin/{id}/refund` (full/partial), plus Kafka `refund-requested-events` from Order Service.
- Port **8086**.

**Order Service changes made alongside Phase 6:**
- New `PaymentInitiatedEventListener` → `PAYMENT_PENDING → PAYMENT_PROCESSING`.
- Cancelling a `CONFIRMED`/`PAYMENT_PROCESSING` order now also enqueues `RefundRequestedEvent`.
- **Saga races fixed** (found while wiring this): Kafka gives no ordering across topics, so (a) a payment can succeed *after* the customer cancelled — now triggers a refund instead of throwing; (b) a stock reservation can land *after* the cancel's release was already processed as a no-op — now re-requests the release. Saga handlers no longer throw on unexpected states (a throw in a Kafka listener means endless redelivery); they log for manual review instead.
- Gateway: `/api/payments/webhook` public; `/api/{payments,shipments,notifications,orders}/admin/**` require ADMIN.

**Known gap:** cancelling an already-`CONFIRMED` order refunds the money, but the stock had already been permanently deducted, so the release is a no-op — returned goods are restocked by an admin stock-in, not automatically.

**Compilation:** `mvnw compile` across Common, Kafka Contract, Gateway, User, Product, Cart, Inventory, Order, Payment — **succeeds**.

## Rental Service: what was built
Separate service for the owner's gala/shop rentals (port 8089, DB `devansh_rental`, gateway `/api/rentals/**`, ADMIN only). Commercial-first; each property is tagged COMMERCIAL/RESIDENTIAL so residential can use the same model later.

- **Model**: property → unit (gala/shop/office/godown…, status VACANT/OCCUPIED/NOTICE_PERIOD/MAINTENANCE) · tenant (+ KYC document records: type, number, expiry, verified, link to the file; no file storage) · lease (DRAFT → ACTIVE → NOTICE → EXPIRED/TERMINATED, or RENEWED into a new lease).
- **Billing**: one RENT invoice per lease per month (unique lease+month, so the nightly job is idempotent), prorated by days in the first/last month, optional GST on rent. One-off charges (maintenance, electricity, opening arrears). Due day 1–28 + grace days → OVERDUE; late fee (flat or % of unpaid) added once.
- **Collections**: cash/UPI/bank/cheque/TDS. Payments settle the oldest dues first; the rest is an advance used by later invoices automatically. Void reverses allocations. A renewed lease and its predecessors are one account (payments and advances flow across the chain).
- **Deposit**: ledger per lease (received, used for dues → creates a receipt, deducted, refunded, forfeited, moved to renewal). Can't take out more than is held.
- **Rent changes**: scheduled revisions + automatic escalation (% every N months), applied by the nightly job; history kept.
- **Jobs** (zone `rental.zone`, IST): 00:30 rent changes → this month's invoices → overdue/late fees; 09:00 reminders (due in 3 days, overdue every 7 days, agreement ending in 30/7 days), deduplicated by a reminder log. Both can be run from the admin dashboard.
- **Notifications**: `NotificationRequestedEvent` with the tenant's email in `recipientEmail` and `userId` null (tenants aren't app users). New templates in Notification Service: `RENT_INVOICE_ISSUED`, `RENT_DUE_REMINDER`, `RENT_OVERDUE`, `RENT_PAYMENT_RECEIVED`, `RENT_LEASE_EXPIRING`, `RENT_DEPOSIT_REFUNDED`. SMS off by default (`RENTAL_SMS_ENABLED`).
- **Reports**: dashboard (occupancy, rent roll, billed/collected this month, outstanding/overdue, deposits, expiring/ended agreements), arrears ageing (0–30/31–60/61–90/90+), collections by mode/month/property, unit-wise income, deposits.
- **Admin UI**: `/admin/rentals` (dashboard, units, tenants, leases + lease detail, invoices & payments, reports).

## Next step when resuming
Phase 7: Shipping Service.

## (Historical) Phase 6 brief, as originally planned
Phase 6: Payment Service. Needs a provider abstraction (interface) with a mock/local adapter as the default (Razorpay credentials are not available in this environment — implement the Razorpay adapter behind the same interface so it's a config switch, not a code change, when credentials exist) + webhook signature verification + idempotent webhook handling (duplicate callbacks, out-of-order delivery) + a `Payment` entity with its own state machine (INITIATED/PENDING/SUCCESS/FAILED/UNKNOWN/REFUND_PENDING/REFUNDED — note `PaymentStatus` in Devansh Common currently only has PENDING/SUCCESS/FAILED/REFUNDED, missing INITIATED/UNKNOWN/REFUND_PENDING — extend it the same way `OrderStatus` was extended, after grepping for existing usages first) + consume `payment-requested-events` (topic and `PaymentRequestedEvent` already exist from Phase 5) + publish `payment-succeeded-events`/`payment-failed-events`/`refund-requested-events`/`refund-completed-events` (topics and records already exist from Phase 3). Port 8086, app name `PAYMENT-SERVICE`.
