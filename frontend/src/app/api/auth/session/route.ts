import { NextResponse, type NextRequest } from "next/server";
import { REFRESH_COOKIE, USER_COOKIE, decodeUser } from "@/lib/server/session";

/** Who is logged in (non-secret summary only). Null when there is no usable session. */
export async function GET(request: NextRequest) {
  const hasRefresh = Boolean(request.cookies.get(REFRESH_COOKIE)?.value);
  const user = hasRefresh ? decodeUser(request.cookies.get(USER_COOKIE)?.value) : null;
  return NextResponse.json(
    { success: true, message: "Session", data: user },
    { headers: { "Cache-Control": "private, no-store" } },
  );
}
