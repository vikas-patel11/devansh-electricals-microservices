import type { ApiResponse } from "@/types/api";

/** Normalized error for every failed API call, whatever shape the backend (or Spring Security) returned. */
export class ApiClientError extends Error {
  constructor(
    message: string,
    public readonly status: number,
    public readonly code?: string,
    public readonly fieldErrors?: Record<string, string>,
  ) {
    super(message);
    this.name = "ApiClientError";
  }

  get isUnauthorized() {
    return this.status === 401;
  }
}

type Query = Record<string, string | number | boolean | null | undefined | (string | number)[]>;

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  query?: Query;
  headers?: Record<string, string>;
  signal?: AbortSignal;
}

function buildQuery(query?: Query): string {
  if (!query) return "";
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === "") continue;
    if (Array.isArray(value)) value.forEach((v) => params.append(key, String(v)));
    else params.set(key, String(value));
  }
  const qs = params.toString();
  return qs ? `?${qs}` : "";
}

function messageFor(status: number, body: ApiResponse<unknown> | null): string {
  if (body?.error?.validationErrors && Object.keys(body.error.validationErrors).length > 0) {
    return "Please correct the highlighted fields.";
  }
  if (body?.error?.details) return body.error.details;
  if (body?.message) return body.message;
  if (status === 401) return "Please sign in to continue.";
  if (status === 403) return "You don't have permission to do that.";
  if (status === 404) return "We couldn't find what you were looking for.";
  if (status === 429) return "Too many attempts. Please wait a minute and try again.";
  if (status >= 500) return "Something went wrong on our side. Please try again.";
  return "Request failed.";
}

/**
 * Calls the backend through this app's BFF (/api/bff/...), which adds the
 * HttpOnly session tokens. `path` is the gateway path, e.g. "/api/cart".
 */
export async function api<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = "GET", body, query, headers, signal } = options;
  const res = await fetch(`/api/bff${path}${buildQuery(query)}`, {
    method,
    signal,
    headers: {
      Accept: "application/json",
      ...(body !== undefined ? { "Content-Type": "application/json" } : {}),
      ...headers,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (res.status === 204) return undefined as T;

  const json = (await res.json().catch(() => null)) as ApiResponse<T> | null;
  if (!res.ok || json?.success === false) {
    throw new ApiClientError(
      messageFor(res.status, json as ApiResponse<unknown> | null),
      res.status,
      json?.error?.errorCode,
      json?.error?.validationErrors ?? undefined,
    );
  }
  return json?.data as T;
}

export async function apiBlob(path: string): Promise<Blob> {
  const res = await fetch(`/api/bff${path}`, { headers: { Accept: "application/octet-stream" } });
  if (!res.ok || !res.headers.get("content-type")?.toLowerCase().startsWith("application/octet-stream")) {
    const json = (await res.json().catch(() => null)) as ApiResponse<unknown> | null;
    throw new ApiClientError(res.ok ? "Unexpected response while downloading the bill." : messageFor(res.status, json), res.status);
  }
  return res.blob();
}

/** For the cookie-managing auth routes (/api/auth/*), which are not under /api/bff. */
export async function authRoute<T>(path: string, body?: unknown): Promise<T> {
  const res = await fetch(path, {
    method: body === undefined && path.endsWith("session") ? "GET" : "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json" },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });
  const json = (await res.json().catch(() => null)) as ApiResponse<T> | null;
  if (!res.ok || json?.success === false) {
    throw new ApiClientError(
      messageFor(res.status, json as ApiResponse<unknown> | null),
      res.status,
      json?.error?.errorCode,
      json?.error?.validationErrors ?? undefined,
    );
  }
  return json?.data as T;
}
