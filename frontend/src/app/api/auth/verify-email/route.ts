import { NextResponse, type NextRequest } from "next/server";

/**
 * The verification email links to `${APP_BASE_URL}/api/auth/verify-email?token=…`
 * (built by User Service). With APP_BASE_URL pointed at this frontend, that
 * link lands here and is forwarded to the friendly /verify-email page, which
 * performs the actual verification call.
 */
export function GET(request: NextRequest) {
  const token = request.nextUrl.searchParams.get("token") ?? "";
  const target = new URL("/verify-email", request.url);
  if (token) target.searchParams.set("token", token);
  return NextResponse.redirect(target);
}
