// End-to-end check of the running Compose stack with made-up data. CI only.
//   node e2e.mjs              full business flow on an empty stack
//   node e2e.mjs --restored   after backup + restore: old data is there and new orders still work
import { execFileSync } from "node:child_process";
import { readFileSync, writeFileSync } from "node:fs";
import { setTimeout as sleep } from "node:timers/promises";

const SITE = "https://site.localhost";
const API = "https://api.localhost";
const PASSWORD = "Ci-test-Passw0rd!";
const STATE = `${process.env.RUNNER_TEMP ?? "/tmp"}/e2e-state.json`;

function check(label, condition, detail = "") {
  if (!condition) throw new Error(`FAIL  ${label} ${JSON.stringify(detail)}`);
  console.log(`PASS  ${label}`);
}

/** Retries until `probe` returns a truthy value. */
async function waitFor(label, probe, seconds = 180) {
  const deadline = Date.now() + seconds * 1000;
  let last;
  while (Date.now() < deadline) {
    try {
      const value = await probe();
      if (value) {
        console.log(`PASS  ${label}`);
        return value;
      }
    } catch (error) {
      last = error.message;
    }
    await sleep(3000);
  }
  throw new Error(`FAIL  ${label} (timed out) ${last ?? ""}`);
}

class Client {
  cookies = new Map();

  async send(method, url, body) {
    const response = await fetch(url, {
      method,
      redirect: "manual",
      signal: AbortSignal.timeout(30_000),
      headers: {
        "Content-Type": "application/json",
        Cookie: [...this.cookies].map(([name, value]) => `${name}=${value}`).join("; "),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    for (const cookie of response.headers.getSetCookie()) {
      const [pair] = cookie.split(";");
      this.cookies.set(pair.slice(0, pair.indexOf("=")), pair.slice(pair.indexOf("=") + 1));
    }
    const text = await response.text();
    let payload = text;
    try {
      payload = JSON.parse(text);
    } catch {}
    return { status: response.status, payload, location: response.headers.get("location") };
  }

  /** Calls the API through the website's proxy, as the browser does, and returns `data`. */
  async api(method, path, body) {
    const deadline = Date.now() + 180_000;
    let result = await this.send(method, `${SITE}/api/bff${path}`, body);
    // The gateway answers 503 until the service registry has caught up after start.
    while (result.status === 503 && Date.now() < deadline) {
      await sleep(5000);
      result = await this.send(method, `${SITE}/api/bff${path}`, body);
    }
    if (![200, 201].includes(result.status)) {
      throw new Error(`FAIL  ${method} ${path} -> HTTP ${result.status}: ${JSON.stringify(result.payload).slice(0, 400)}`);
    }
    return result.payload.data;
  }
}

const sql = (database, query) =>
  execFileSync("docker", ["compose", "exec", "-T", "postgres", "psql", "-U", "postgres", "-d", database, "-Atc", query], {
    encoding: "utf8",
  }).trim();

const status = async (path) => (await new Client().send("GET", path)).status;

async function login(email) {
  const client = new Client();
  const result = await client.send("POST", `${SITE}/api/auth/login`, { identifier: email, password: PASSWORD });
  check(`login works for ${email}`, result.status === 200, result);
  return client;
}

async function register(email, mobile) {
  const client = new Client();
  await client.api("POST", "/api/auth/register", { firstName: "Ci", lastName: "Tester", email, mobile, password: PASSWORD });
  const early = await client.send("POST", `${SITE}/api/auth/login`, { identifier: email, password: PASSWORD });
  check(`unverified ${email} cannot log in`, early.status === 401, early);
  const token = sql("devansh_users", `select email_verification_token from users where email='${email}'`);
  await client.api("GET", `/api/auth/verify-email?token=${token}`);
}

const payment = (admin, orderId) => admin.api("GET", `/api/payments/order/${orderId}`);

const waitOrder = (client, orderId, wanted, label) =>
  waitFor(`${label}: order reaches ${wanted}`, async () => (await client.api("GET", `/api/orders/${orderId}`)).status === wanted);

const waitPayment = (admin, orderId, wanted, label) =>
  waitFor(`${label}: payment becomes ${wanted}`, async () => (await payment(admin, orderId)).status === wanted);

async function placeOrder(customer, admin, { variant, address }, method, label) {
  await customer.api("POST", "/api/cart/items", { variantId: variant, quantity: 1 });
  const body = { shippingAddressId: address, paymentMethod: method };
  if (method === "UPI") body.paymentReference = "UTR123456789012";
  const orderId = (await customer.api("POST", "/api/orders/checkout", body)).id;
  await waitOrder(customer, orderId, "PAYMENT_PROCESSING", label);
  const pending = await payment(admin, orderId);
  check(`${label}: payment waits for the shop`, pending.status === "PENDING" && pending.provider === "MANUAL", pending);
  return { orderId, paymentId: pending.id };
}

async function fullFlow() {
  for (const path of ["/", "/products", "/login", "/register"]) {
    check(`page ${path} loads over HTTPS`, (await status(SITE + path)) === 200);
  }
  for (const path of ["/checkout", "/admin", "/api/auth/verify-email?token=x"]) {
    const result = await new Client().send("GET", SITE + path);
    const target = new URL(result.location ?? "", SITE);
    check(`${path} redirects within the website`, [302, 307].includes(result.status) && target.origin === SITE, {
      status: result.status,
      location: result.location,
    });
  }

  await waitFor("public API serves the catalogue", async () => (await status(`${API}/api/products`)) === 200);
  check("health endpoints are not public", (await status(`${API}/actuator/health`)) === 404);
  check("orders need a login", (await status(`${API}/api/orders`)) === 401);

  const run = String(Date.now() % 10_000_000).padStart(9, "0");
  const adminEmail = `admin${run}@example.com`;
  const customerEmail = `customer${run}@example.com`;
  await register(adminEmail, `9${run}`);
  await register(customerEmail, `8${run}`);
  sql("devansh_users", `update users set role='ADMIN' where email='${adminEmail}'`);
  const admin = await login(adminEmail);
  const customer = await login(customerEmail);

  const category = (await admin.api("POST", "/api/products/admin/categories", { name: `CI Fans ${run}` })).id;
  const brand = (await admin.api("POST", "/api/products/admin/brands", { name: `CI Brand ${run}` })).id;
  const product = (await admin.api("POST", "/api/products/admin", { name: `CI Ceiling Fan ${run}`, categoryId: category })).id;
  const variant = (
    await admin.api("POST", "/api/products/admin/variants", {
      productId: product, brandId: brand, sku: `CI-${run}`, price: 1000, unit: "piece",
    })
  ).id;

  await waitFor("new product reaches inventory through Kafka", () =>
    sql("devansh_inventory", `select count(*) from inventory_items where variant_id=${variant}`) === "1");
  await admin.api("POST", "/api/inventory/admin/stock-in", { variantId: variant, quantity: 10 });
  await admin.api("GET", "/api/rentals/properties");
  console.log("PASS  rental service answers the admin");

  const address = (
    await customer.api("POST", "/api/users/addresses", {
      recipientName: "Ci Tester", phone: "9876543210", line1: "1 Test Street",
      city: "Pune", state: "Maharashtra", pincode: "411001",
    })
  ).id;
  const item = { variant, address };

  // Cash on delivery: accept, ship, deliver, collect the cash.
  let order = await placeOrder(customer, admin, item, "COD", "COD");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/accept-cod`);
  await waitOrder(customer, order.orderId, "CONFIRMED", "COD accepted");
  check("COD: cash not yet recorded", (await payment(admin, order.orderId)).status === "PENDING");
  const shipment = await waitFor("COD: shipment is created", () => admin.api("GET", `/api/shipments/order/${order.orderId}`));
  await admin.api("POST", `/api/shipments/admin/${shipment.id}/dispatch`, {});
  await admin.api("PATCH", `/api/shipments/admin/${shipment.id}/status`, { status: "DELIVERED" });
  await waitOrder(customer, order.orderId, "COMPLETED", "COD delivered");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/confirm`);
  await waitPayment(admin, order.orderId, "SUCCESS", "COD cash received");

  // UPI: confirm, then cancel and refund by hand.
  order = await placeOrder(customer, admin, item, "UPI", "UPI");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/confirm`);
  await waitOrder(customer, order.orderId, "CONFIRMED", "UPI confirmed");
  await admin.api("POST", `/api/orders/admin/${order.orderId}/cancel`, { reason: "CI refund test" });
  await waitOrder(customer, order.orderId, "CANCELLED", "UPI cancelled");
  await waitPayment(admin, order.orderId, "REFUND_PENDING", "UPI cancelled");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/mark-refunded`);
  await waitPayment(admin, order.orderId, "REFUNDED", "UPI refund sent");

  order = await placeOrder(customer, admin, item, "UPI", "UPI not received");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/reject`);
  await waitOrder(customer, order.orderId, "PAYMENT_FAILED", "UPI rejected");

  order = await placeOrder(customer, admin, item, "COD", "COD cancelled");
  await customer.api("POST", `/api/orders/${order.orderId}/cancel`, { reason: "CI cancel test" });
  await waitOrder(customer, order.orderId, "CANCELLED", "COD cancelled");
  await waitPayment(admin, order.orderId, "FAILED", "COD cancelled");

  // Only the delivered order's unit is gone: cancelled and rejected orders put theirs back, even after confirmation.
  await waitFor("stock is 9 available, 0 reserved", () =>
    sql("devansh_inventory", `select available_quantity, reserved_quantity from inventory_items where variant_id=${variant}`) === "9|0");

  const today = new Date(Date.now() + 5.5 * 3600_000).toISOString().slice(0, 10);
  const daily = await admin.api("GET", `/api/payments/admin/daily?date=${today}`);
  check("daily report: 2360 received, 1180 refunded", Number(daily.captured) === 2360 && Number(daily.refunded) === 1180, daily);
  await waitFor("notifications are recorded", () => Number(sql("devansh_notifications", "select count(*) from notifications")) > 0);

  writeFileSync(STATE, JSON.stringify({ adminEmail, customerEmail, ...item }));
}

async function afterRestore() {
  const state = JSON.parse(readFileSync(STATE, "utf8"));
  await waitFor("public API is back", async () => (await status(`${API}/api/products`)) === 200);
  const admin = await login(state.adminEmail);
  const customer = await login(state.customerEmail);
  const orders = await customer.api("GET", "/api/orders");
  check("all 4 earlier orders survived the restore", orders.totalElements === 4, orders.totalElements);
  const order = await placeOrder(customer, admin, state, "COD", "after restore");
  await admin.api("POST", `/api/payments/admin/${order.paymentId}/accept-cod`);
  await waitOrder(customer, order.orderId, "CONFIRMED", "new order after restore");
}

try {
  await (process.argv.includes("--restored") ? afterRestore() : fullFlow());
} catch (error) {
  console.error(error.message);
  process.exit(1);
}
