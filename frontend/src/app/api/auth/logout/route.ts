import { NextResponse, type NextRequest } from "next/server";
import { gatewayFetch } from "@/lib/server/gateway";
import { ACCESS_COOKIE, REFRESH_COOKIE, clearSessionCookies } from "@/lib/server/session";

/**
 * Revokes the refresh token and blacklists the current access token on the
 * backend, then clears the cookies. Cookies are cleared even if the backend
 * call fails — the user asked to log out of this browser either way.
 */
export async function POST(request: NextRequest) {
  const accessToken = request.cookies.get(ACCESS_COOKIE)?.value;
  const refreshToken = request.cookies.get(REFRESH_COOKIE)?.value;

  if (refreshToken) {
    try {
      await gatewayFetch("/api/auth/logout", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          ...(accessToken ? { Authorization: `Bearer ${accessToken}` } : {}),
        },
        body: JSON.stringify({ refreshToken }),
      });
    } catch {
      // Backend unreachable — still clear the local session below.
    }
  }

  const response = NextResponse.json({ success: true, message: "Logged out" });
  clearSessionCookies(response);
  return response;
}
