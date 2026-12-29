/** Minimal JSON client. Turns RFC 7807 problem responses into {@link ApiError}. */

export interface FieldViolation {
  field: string;
  message: string;
}

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly code: string,
    readonly fieldErrors: FieldViolation[] = [],
  ) {
    super(message);
  }
}

/** How long to wait for an answer before giving up. */
export const REQUEST_TIMEOUT_MS = 15_000;

export async function request<T>(
  url: string,
  init: RequestInit = {},
): Promise<{ status: number; data: T }> {
  let response: Response;
  let body;
  const abort = new AbortController();
  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    abort.abort();
  }, REQUEST_TIMEOUT_MS);
  const cancel = () => abort.abort();
  init.signal?.addEventListener('abort', cancel);
  try {
    response = await fetch(url, {
      ...init,
      signal: abort.signal,
      headers: { 'Content-Type': 'application/json', ...init.headers },
    });
    // Read here, so that the time limit covers the body too. 204 has none; a proxy error page is not JSON.
    body = await response.json().catch((error: unknown) => {
      if (abort.signal.aborted) throw error;
      return undefined;
    });
  } catch (error) {
    // An aborted request is not a failure the user should hear about.
    if (init.signal?.aborted) throw error;
    if (timedOut) {
      throw new ApiError('The server took too long to answer. Try again.', 0, 'TIMEOUT');
    }
    throw new ApiError('Cannot reach the server. Check your connection and try again.', 0, 'NETWORK');
  } finally {
    clearTimeout(timer);
    init.signal?.removeEventListener('abort', cancel);
  }

  if (!response.ok) {
    throw new ApiError(
      body?.detail ?? `The server returned an error (${response.status}).`,
      response.status,
      body?.code ?? 'UNKNOWN',
      body?.errors ?? [],
    );
  }
  if (body === undefined && response.status !== 204) {
    throw new ApiError('The server sent an unexpected answer. Try again.', response.status, 'BAD_RESPONSE');
  }
  return { status: response.status, data: body as T };
}
