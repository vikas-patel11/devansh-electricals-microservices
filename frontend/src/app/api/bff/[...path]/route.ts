import { NextResponse, type NextRequest } from "next/server";
import { gatewayFetch, gatewayUnavailable, refreshSession } from "@/lib/server/gateway";
import { ACCESS_COOKIE, REFRESH_COOKIE, clearSessionCookies, setSessionCookies } from "@/lib/server/session";
import type { AuthResponse } from "@/types/api";

/**
 * Backend-for-frontend proxy: /api/bff/api/... → API Gateway /api/...
 *
 * - Attaches the HttpOnly access token as a Bearer header.
 * - If there's no live access token but a refresh token exists, refreshes first.
 * - If the gateway still answers 401, refreshes once and retries.
 * - Only /api/** paths are forwarded; login/refresh/logout have their own
 *   handlers (they manage the cookies) and /internal/** is never reachable.
 */
const BLOCKED = [/^api\/auth\/(login|refresh|logout)$/, /^internal\//];
// x-forwarded-for keeps the per-visitor auth rate limit meaningful behind this proxy.
const FORWARDED_HEADERS = ["content-type", "accept", "idempotency-key", "x-forwarded-for"];

async function handle(request: NextRequest, ctx: RouteContext<"/api/bff/[...path]">) {
  const { path } = await ctx.params;
  const target = path.join("/");
  if (!target.startsWith("api/") || BLOCKED.some((re) => re.test(target))) {
    return NextResponse.json({ success: false, message: "Not found" }, { status: 404 });
  }

  const url = `/${target}${request.nextUrl.search}`;
  const body = ["GET", "HEAD"].includes(request.method) ? undefined : await request.text();

  let accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;
  let refreshed: AuthResponse | null = null;
  let sessionInvalid = false;

  if (!accessToken && refreshToken) {
    refreshed = await refreshSession(refreshToken);
    if (refreshed) accessToken = refreshed.accessToken;
    else sessionInvalid = true;
  }

  const send = (token: string | undefined) => {
    const headers = new Headers();
    for (const name of FORWARDED_HEADERS) {
      const value = request.headers.get(name);
      if (value) headers.set(name, value);
    }
    if (token) headers.set("Authorization", `Bearer ${token}`);
    return gatewayFetch(url, { method: request.method, headers, body: body || undefined });
  };

  let upstream: Response;
  try {
    upstream = await send(accessToken);
    if (upstream.status === 401 && refreshToken && !refreshed && !sessionInvalid) {
      refreshed = await refreshSession(refreshToken);
      if (refreshed) upstream = await send(refreshed.accessToken);
      else sessionInvalid = true;
    }
  } catch {
    return gatewayUnavailable();
  }

  const response = new NextResponse(upstream.status === 204 ? null : upstream.body, {
    status: upstream.status,
    headers: {
      "Content-Type": upstream.headers.get("content-type") ?? "application/json",
      // User-specific responses must never be stored by shared caches.
      "Cache-Control": "private, no-store",
    },
  });
  if (refreshed) setSessionCookies(response, refreshed);
  if (sessionInvalid) clearSessionCookies(response);
  return response;
}

export const GET = handle;
export const POST = handle;
export const PUT = handle;
export const PATCH = handle;
export const DELETE = handle;
