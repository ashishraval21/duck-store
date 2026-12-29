import { afterEach, describe, expect, it, vi } from 'vitest';
import { REQUEST_TIMEOUT_MS, request } from './client';

/** A server that never answers; the promise settles only if the request is aborted. */
const silence = (_url: string, init?: RequestInit) =>
  new Promise<Response>((_, reject) => {
    init?.signal?.addEventListener('abort', () => reject(new DOMException('aborted', 'AbortError')));
  });

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('request', () => {
  it('gives up on a silent server', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', silence);

    const outcome = expect(request('/api')).rejects.toMatchObject({ code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS);

    await outcome;
  });

  it('gives up on an answer whose body never ends', async () => {
    vi.useFakeTimers();
    vi.stubGlobal('fetch', async (_url: string, init?: RequestInit) => {
      const body = new ReadableStream({
        start: (stream) => init?.signal?.addEventListener('abort', () => stream.error(init.signal?.reason)),
      });
      return new Response(body, { status: 200 });
    });

    const outcome = expect(request('/api')).rejects.toMatchObject({ code: 'TIMEOUT' });
    await vi.advanceTimersByTimeAsync(REQUEST_TIMEOUT_MS);

    await outcome;
  });

  it('refuses a successful answer that is not JSON', async () => {
    vi.stubGlobal('fetch', async () => new Response('<html></html>', { status: 200 }));

    await expect(request('/api')).rejects.toMatchObject({ code: 'BAD_RESPONSE', status: 200 });
  });

  it('accepts an empty 204', async () => {
    vi.stubGlobal('fetch', async () => new Response(null, { status: 204 }));

    await expect(request('/api')).resolves.toEqual({ status: 204, data: undefined });
  });

  it('stays quiet when the caller aborts', async () => {
    vi.stubGlobal('fetch', silence);
    const caller = new AbortController();

    const outcome = expect(request('/api', { signal: caller.signal })).rejects.toMatchObject({ name: 'AbortError' });
    caller.abort();

    await outcome;
  });
});
