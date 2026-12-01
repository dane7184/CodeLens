import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

import {
  ApiError,
  apiRequest,
  errorMessage,
  setAccessToken,
  setRefreshHandler,
} from "@/lib/api/client";

function jsonResponse(status: number, body: unknown) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json" },
  });
}

const ok = (data: unknown) =>
  jsonResponse(200, { success: true, data, error: null, timestamp: "2026-01-01T00:00:00Z" });

const failure = (status: number, code: string, message: string, details: unknown[] = []) =>
  jsonResponse(status, {
    success: false,
    data: null,
    error: { code, message, details },
    timestamp: "2026-01-01T00:00:00Z",
  });

/** Awaits a request that is expected to fail and returns the ApiError it threw. */
async function rejection(request: Promise<unknown>): Promise<ApiError> {
  try {
    await request;
  } catch (error) {
    if (error instanceof ApiError) return error;
    throw error;
  }
  throw new Error("Expected the request to fail");
}

describe("apiRequest", () => {
  const fetchMock = vi.fn<typeof fetch>();

  beforeEach(() => {
    vi.stubGlobal("fetch", fetchMock);
    setAccessToken(null);
    setRefreshHandler(null);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    fetchMock.mockReset();
  });

  it("unwraps the data from a successful envelope", async () => {
    fetchMock.mockResolvedValueOnce(ok({ id: "a1" }));

    await expect(apiRequest("/analyses/a1")).resolves.toEqual({ id: "a1" });

    const [url, init] = fetchMock.mock.calls[0];
    expect(String(url)).toBe("http://localhost:8080/api/v1/analyses/a1");
    expect(init?.method).toBe("GET");
    expect(init?.credentials).toBe("omit");
  });

  it("sends the bearer token, a JSON body and query parameters", async () => {
    setAccessToken("token-123");
    fetchMock.mockResolvedValueOnce(ok(null));

    await apiRequest("/analyses", {
      method: "POST",
      body: { sourceCode: "x" },
      query: { page: 0, q: "", language: undefined, size: 10 },
    });

    const [url, init] = fetchMock.mock.calls[0];
    // Empty and undefined filters are left out of the URL.
    expect(String(url)).toBe("http://localhost:8080/api/v1/analyses?page=0&size=10");
    expect((init?.headers as Record<string, string>).Authorization).toBe("Bearer token-123");
    expect((init?.headers as Record<string, string>)["Content-Type"]).toBe("application/json");
    expect(init?.body).toBe('{"sourceCode":"x"}');
  });

  it("turns an error envelope into an ApiError with code and field details", async () => {
    fetchMock.mockResolvedValueOnce(
      failure(400, "VALIDATION_FAILED", "The request contains invalid fields.", [
        { field: "language", message: "Select a programming language." },
      ]),
    );

    const error = await rejection(apiRequest("/analyses", { method: "POST", body: {} }));

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(400);
    expect(error.code).toBe("VALIDATION_FAILED");
    expect(error.details).toEqual([{ field: "language", message: "Select a programming language." }]);
    expect(errorMessage(error)).toBe("The request contains invalid fields.");
  });

  it("reports rate limiting with the server's message", async () => {
    fetchMock.mockResolvedValueOnce(failure(429, "RATE_LIMITED", "You have reached the analysis limit."));

    const error = await rejection(apiRequest("/analyses", { method: "POST", body: {} }));

    expect(error.status).toBe(429);
    expect(error.message).toBe("You have reached the analysis limit.");
  });

  it("handles a failure response that is not JSON", async () => {
    fetchMock.mockResolvedValueOnce(new Response("<html>Bad Gateway</html>", { status: 502 }));

    const error = await rejection(apiRequest("/health", { auth: false }));

    expect(error).toBeInstanceOf(ApiError);
    expect(error.status).toBe(502);
    expect(error.code).toBe("UNEXPECTED_ERROR");
    // Nothing from the raw body leaks into the message shown to users.
    expect(error.message).not.toContain("html");
  });

  it("reports an unreachable server as a network error", async () => {
    fetchMock.mockRejectedValueOnce(new TypeError("Failed to fetch"));

    const error = await rejection(apiRequest("/health", { auth: false }));

    expect(error).toBeInstanceOf(ApiError);
    expect(error.isNetworkError).toBe(true);
    expect(error.message).toContain("Could not reach the CodeLens API");
  });

  it("refreshes the session once after a 401 and retries with the new token", async () => {
    setAccessToken("expired");
    const refresh = vi.fn().mockResolvedValue("fresh");
    setRefreshHandler(refresh);
    fetchMock
      .mockResolvedValueOnce(failure(401, "UNAUTHENTICATED", "Sign in to continue."))
      .mockResolvedValueOnce(ok({ id: "a1" }));

    await expect(apiRequest("/analyses/a1")).resolves.toEqual({ id: "a1" });

    expect(refresh).toHaveBeenCalledTimes(1);
    expect(fetchMock).toHaveBeenCalledTimes(2);
    const retryHeaders = fetchMock.mock.calls[1][1]?.headers as Record<string, string>;
    expect(retryHeaders.Authorization).toBe("Bearer fresh");
  });

  it("shares one refresh between requests that fail at the same time", async () => {
    setAccessToken("expired");
    const refresh = vi.fn().mockResolvedValue("fresh");
    setRefreshHandler(refresh);
    fetchMock.mockImplementation(async (_url, init) => {
      const headers = init?.headers as Record<string, string>;
      return headers.Authorization === "Bearer fresh"
        ? ok("done")
        : failure(401, "UNAUTHENTICATED", "Sign in to continue.");
    });

    await expect(Promise.all([apiRequest("/a"), apiRequest("/b"), apiRequest("/c")])).resolves.toEqual([
      "done",
      "done",
      "done",
    ]);
    expect(refresh).toHaveBeenCalledTimes(1);
  });

  it("surfaces the 401 when the session cannot be refreshed", async () => {
    setRefreshHandler(vi.fn().mockResolvedValue(null));
    fetchMock.mockResolvedValueOnce(failure(401, "UNAUTHENTICATED", "Sign in to continue."));

    const error = await rejection(apiRequest("/analyses"));

    expect(error.status).toBe(401);
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });

  it("does not attempt a refresh for unauthenticated calls", async () => {
    const refresh = vi.fn().mockResolvedValue("fresh");
    setRefreshHandler(refresh);
    fetchMock.mockResolvedValueOnce(failure(401, "INVALID_CREDENTIALS", "Incorrect email or password."));

    const error = await rejection(apiRequest("/auth/login", { method: "POST", body: {}, auth: false }));

    expect(error.code).toBe("INVALID_CREDENTIALS");
    expect(refresh).not.toHaveBeenCalled();
  });

  it("gives a generic message for errors that did not come from the API", () => {
    expect(errorMessage(new Error("Cannot read properties of undefined"))).toBe(
      "Something went wrong. Please try again.",
    );
  });
});
