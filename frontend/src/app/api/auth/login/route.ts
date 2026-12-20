import { NextResponse, type NextRequest } from "next/server";
import { gatewayFetch, gatewayUnavailable } from "@/lib/server/gateway";
import { setSessionCookies, toSessionUser } from "@/lib/server/session";
import type { ApiResponse, AuthResponse } from "@/types/api";

/**
 * Logs in against User Service and stores the tokens in HttpOnly cookies.
 * The response body deliberately contains only the user summary — the
 * access and refresh tokens never reach browser JavaScript.
 */
export async function POST(request: NextRequest) {
  let payload: unknown;
  try {
    payload = await request.json();
  } catch {
    return NextResponse.json({ success: false, message: "Invalid request body" }, { status: 400 });
  }

  let res: Response;
  try {
    res = await gatewayFetch("/api/auth/login", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        // Keep the per-IP login rate limit meaningful behind this proxy.
        "X-Forwarded-For": request.headers.get("x-forwarded-for") ?? "",
      },
      body: JSON.stringify(payload),
    });
  } catch {
    return gatewayUnavailable();
  }

  const body = (await res.json().catch(() => null)) as ApiResponse<AuthResponse> | null;
  if (!res.ok || !body?.data) {
    return NextResponse.json(body ?? { success: false, message: "Login failed" }, { status: res.status || 500 });
  }

  const response = NextResponse.json({ success: true, message: body.message, data: toSessionUser(body.data) });
  setSessionCookies(response, body.data);
  return response;
}
