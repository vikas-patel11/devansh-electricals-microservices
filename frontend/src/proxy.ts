import { NextResponse, type NextRequest } from "next/server";

/**
 * Optimistic route protection (UX only). Redirects signed-out visitors away
 * from private pages and non-staff away from /admin before anything renders.
 * This is NOT the security boundary — every API call is still authorized by
 * the API Gateway and by each microservice's own JWT filter.
 */
const REFRESH_COOKIE = "de_rt";
const USER_COOKIE = "de_user";
const STAFF_ROLES = new Set(["ADMIN", "SELLER"]);

function roleFromCookie(value: string | undefined): string | null {
  if (!value) return null;
  try {
    const json = atob(value.replace(/-/g, "+").replace(/_/g, "/"));
    return (JSON.parse(json) as { role?: string }).role ?? null;
  } catch {
    return null;
  }
}

export function proxy(request: NextRequest) {
  const { pathname, search } = request.nextUrl;
  const signedIn = Boolean(request.cookies.get(REFRESH_COOKIE)?.value);

  if (!signedIn) {
    const login = new URL("/login", request.url);
    login.searchParams.set("next", pathname + search);
    return NextResponse.redirect(login);
  }

  if (pathname.startsWith("/admin")) {
    const role = roleFromCookie(request.cookies.get(USER_COOKIE)?.value);
    if (!role || !STAFF_ROLES.has(role)) {
      return NextResponse.redirect(new URL("/", request.url));
    }
  }

  return NextResponse.next();
}

export const config = {
  matcher: ["/account/:path*", "/cart", "/checkout/:path*", "/admin/:path*"],
};
