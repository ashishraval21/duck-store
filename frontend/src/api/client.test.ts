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

  it('stays quiet when the caller aborts', async () => {
    vi.stubGlobal('fetch', silence);
    const caller = new AbortController();

    const outcome = expect(request('/api', { signal: caller.signal })).rejects.toMatchObject({ name: 'AbortError' });
    caller.abort();

    await outcome;
  });
});
