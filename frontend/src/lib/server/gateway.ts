import "server-only";
import type { ApiResponse, AuthResponse } from "@/types/api";

/**
 * Server-only gateway address. Deliberately NOT a NEXT_PUBLIC_ variable: the
 * browser never talks to the gateway directly — every call goes through this
 * app's own route handlers, which attach the HttpOnly session tokens.
 */
export const GATEWAY_URL = (process.env.API_GATEWAY_URL ?? "http://localhost:8080").replace(/\/$/, "");

export async function gatewayFetch(path: string, init: RequestInit = {}): Promise<Response> {
  return fetch(`${GATEWAY_URL}${path.startsWith("/") ? path : `/${path}`}`, {
    ...init,
    cache: "no-store",
    signal: init.signal ?? AbortSignal.timeout(15_000),
  });
}

/** Exchanges a refresh token for a new access token. Null when the refresh token is invalid/expired/revoked. */
export async function refreshSession(refreshToken: string): Promise<AuthResponse | null> {
  try {
    const res = await gatewayFetch("/api/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
    if (!res.ok) return null;
    const body = (await res.json()) as ApiResponse<AuthResponse>;
    return body.data ?? null;
  } catch {
    return null;
  }
}

/** A consistent ApiResponse-shaped error for failures that never reached the backend. */
export function gatewayUnavailable(): Response {
  const body: ApiResponse<never> = {
    success: false,
    message: "Service unavailable",
    error: {
      statusCode: 503,
      errorCode: "SERVICE_UNAVAILABLE",
      details: "We couldn't reach the store right now. Please try again in a moment.",
    },
  };
  return Response.json(body, { status: 503 });
}
