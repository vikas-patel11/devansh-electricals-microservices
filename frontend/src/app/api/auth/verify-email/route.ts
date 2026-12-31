import { NextResponse, type NextRequest } from "next/server";

/**
 * The verification email links to `${APP_BASE_URL}/api/auth/verify-email?token=…`
 * (built by User Service). With APP_BASE_URL pointed at this frontend, that
 * link lands here and is forwarded to the friendly /verify-email page, which
 * performs the actual verification call.
 */
export function GET(request: NextRequest) {
  const token = request.nextUrl.searchParams.get("token") ?? "";
  // Relative on purpose: behind a proxy, request.url holds the server's own bind address, not the website's.
  const location = token ? `/verify-email?${new URLSearchParams({ token })}` : "/verify-email";
  return new NextResponse(null, { status: 307, headers: { Location: location } });
}
