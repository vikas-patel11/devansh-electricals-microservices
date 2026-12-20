import "server-only";
import type { NextResponse } from "next/server";
import type { AuthResponse, SessionUser } from "@/types/api";

/**
 * Session = three HttpOnly cookies set by the BFF route handlers.
 * JavaScript in the browser can never read the tokens; it only learns who is
 * logged in through GET /api/auth/session, which returns the non-secret
 * user summary below.
 */
export const ACCESS_COOKIE = "de_at";
export const REFRESH_COOKIE = "de_rt";
export const USER_COOKIE = "de_user";

const REFRESH_MAX_AGE = 7 * 24 * 60 * 60; // matches the backend's 7-day refresh token

function baseCookie() {
  return {
    httpOnly: true,
    sameSite: "lax" as const,
    secure: process.env.NODE_ENV === "production",
    path: "/",
  };
}

export function encodeUser(user: SessionUser): string {
  return Buffer.from(JSON.stringify(user), "utf8").toString("base64url");
}

export function decodeUser(value: string | undefined): SessionUser | null {
  if (!value) return null;
  try {
    const parsed = JSON.parse(Buffer.from(value, "base64url").toString("utf8")) as SessionUser;
    return parsed && typeof parsed.userId === "number" ? parsed : null;
  } catch {
    return null;
  }
}

export function toSessionUser(auth: AuthResponse): SessionUser {
  return {
    userId: auth.userId,
    email: auth.email,
    firstName: auth.firstName,
    lastName: auth.lastName,
    role: auth.role,
  };
}

export function setSessionCookies(response: NextResponse, auth: AuthResponse) {
  // Expire the access cookie slightly before the JWT itself so the BFF refreshes
  // proactively instead of sending a token that dies mid-flight.
  const accessMaxAge = Math.max(30, Math.floor(auth.expiresIn / 1000) - 30);
  response.cookies.set(ACCESS_COOKIE, auth.accessToken, { ...baseCookie(), maxAge: accessMaxAge });
  response.cookies.set(REFRESH_COOKIE, auth.refreshToken, { ...baseCookie(), maxAge: REFRESH_MAX_AGE });
  response.cookies.set(USER_COOKIE, encodeUser(toSessionUser(auth)), { ...baseCookie(), maxAge: REFRESH_MAX_AGE });
}

export function clearSessionCookies(response: NextResponse) {
  for (const name of [ACCESS_COOKIE, REFRESH_COOKIE, USER_COOKIE]) {
    response.cookies.set(name, "", { ...baseCookie(), maxAge: 0 });
  }
}
