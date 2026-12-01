import { API_BASE_URL } from "@/lib/constants";

export interface FieldError {
  field: string;
  message: string;
}

interface ErrorBody {
  code: string;
  message: string;
  details?: FieldError[] | null;
}

interface Envelope<T> {
  success: boolean;
  data: T | null;
  error: ErrorBody | null;
  timestamp: string;
}

export class ApiError extends Error {
  readonly status: number;
  readonly code: string;
  readonly details: FieldError[];

  constructor(status: number, code: string, message: string, details: FieldError[] = []) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.details = details;
  }

  get isNetworkError() {
    return this.status === 0;
  }
}

/** Human-readable message for any thrown value, safe to show in the UI. */
export function errorMessage(error: unknown): string {
  if (error instanceof ApiError) return error.message;
  return "Something went wrong. Please try again.";
}

// The access token lives in memory only. The refresh token is an httpOnly
// cookie the browser sends to /auth/* and that scripts cannot read.
let accessToken: string | null = null;
let refreshHandler: (() => Promise<string | null>) | null = null;
let refreshInFlight: Promise<string | null> | null = null;

export function setAccessToken(token: string | null) {
  accessToken = token;
}

export function getAccessToken() {
  return accessToken;
}

/** Registered by the auth provider so the client can renew an expired token. */
export function setRefreshHandler(handler: (() => Promise<string | null>) | null) {
  refreshHandler = handler;
}

/**
 * Renews the session. Concurrent callers share one request, because refresh
 * tokens rotate and a second parallel call would present a spent token.
 */
export function refreshSession(): Promise<string | null> {
  if (!refreshHandler) return Promise.resolve(null);
  if (!refreshInFlight) {
    refreshInFlight = refreshHandler().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

export interface RequestOptions {
  method?: "GET" | "POST" | "PUT" | "PATCH" | "DELETE";
  body?: unknown;
  query?: Record<string, string | number | boolean | null | undefined>;
  /** Attach the bearer token and retry once after a refresh on 401. Default true. */
  auth?: boolean;
  /** Send cookies (needed for the auth endpoints). Default false. */
  credentials?: boolean;
  signal?: AbortSignal;
}

function buildUrl(path: string, query?: RequestOptions["query"]) {
  const url = new URL(`${API_BASE_URL}/api/v1${path}`);
  if (query) {
    for (const [key, value] of Object.entries(query)) {
      if (value !== undefined && value !== null && value !== "") {
        url.searchParams.set(key, String(value));
      }
    }
  }
  return url.toString();
}

async function send<T>(path: string, options: RequestOptions, token: string | null): Promise<T> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (options.body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;

  let response: Response;
  try {
    response = await fetch(buildUrl(path, options.query), {
      method: options.method ?? "GET",
      headers,
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
      credentials: options.credentials ? "include" : "omit",
      signal: options.signal,
    });
  } catch (cause) {
    if (cause instanceof DOMException && cause.name === "AbortError") throw cause;
    throw new ApiError(
      0,
      "NETWORK_ERROR",
      "Could not reach the CodeLens API. Check that the backend is running.",
    );
  }

  let envelope: Envelope<T> | null = null;
  if (response.status !== 204) {
    try {
      envelope = (await response.json()) as Envelope<T>;
    } catch {
      envelope = null;
    }
  }

  if (!response.ok || (envelope && !envelope.success)) {
    const error = envelope?.error;
    throw new ApiError(
      response.status,
      error?.code ?? "UNEXPECTED_ERROR",
      error?.message ?? `Request failed with status ${response.status}.`,
      error?.details ?? [],
    );
  }

  return (envelope?.data ?? null) as T;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const useAuth = options.auth ?? true;
  try {
    return await send<T>(path, options, useAuth ? accessToken : null);
  } catch (error) {
    if (useAuth && error instanceof ApiError && error.status === 401) {
      const renewed = await refreshSession();
      if (renewed) return send<T>(path, options, renewed);
    }
    throw error;
  }
}
