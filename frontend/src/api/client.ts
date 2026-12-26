const messages: Record<number, string> = {
  401: "Sign in to continue.",
  403: "This item is unavailable.",
  404: "This item is unavailable.",
  409: "This item changed. Refresh before continuing.",
  429: "Too many requests. Try again later.",
};

export class ApiError extends Error {
  constructor(
    readonly status: number,
    message: string,
    readonly code?: string,
    readonly requestId?: string,
  ) {
    super(message);
  }
}

export async function getJson(
  path: `/${string}`,
  signal?: AbortSignal,
  method: "GET" | "POST" | "PATCH" = "GET",
  payload?: unknown,
  token?: string,
  idempotencyKey?: string,
): Promise<unknown> {
  if (method !== "GET" && globalThis.navigator?.onLine === false) {
    throw new ApiError(0, "Reconnect to make changes.", "OFFLINE");
  }
  const timeout = AbortSignal.timeout(15000);
  let response: Response;
  try {
    response = await fetch("/api/v1" + path, {
      cache: "no-store",
      redirect: "error",
      method,
      body: JSON.stringify(payload),
      headers: {
        Accept: "application/json, application/problem+json",
        "X-BalanceHub": "1",
        ...(idempotencyKey ? { "Idempotency-Key": idempotencyKey } : {}),
        ...(payload ? { "Content-Type": "application/json" } : {}),
        ...(token ? { Authorization: "Bearer " + token } : {}),
      },
      signal: signal ? AbortSignal.any([signal, timeout]) : timeout,
    });
    if (response.status === 204) return;
    const body = await response.text();
    let data: unknown;
    try {
      data = JSON.parse(body);
    } catch {
      if (response.ok)
        throw new ApiError(response.status, "Unexpected response. Try again.");
    }
    if (response.ok) return data;
    const problem = data && typeof data === "object" ? data : {};
    throw new ApiError(
      response.status,
      messages[response.status] ??
        "Could not load this information. Try again.",
      "code" in problem && typeof problem.code === "string"
        ? problem.code
        : undefined,
      "requestId" in problem && typeof problem.requestId === "string"
        ? problem.requestId
        : undefined,
    );
  } catch (error) {
    if (signal?.aborted || error instanceof ApiError) throw error;
    throw new ApiError(
      0,
      timeout.aborted
        ? "Request timed out. Try again."
        : "Check your connection and try again.",
    );
  }
}
