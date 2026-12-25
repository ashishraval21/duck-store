import { useCallback, useRef } from 'react';

/** `crypto.randomUUID` needs HTTPS or localhost; `getRandomValues` works everywhere. */
function newKey(): string {
  return Array.from(crypto.getRandomValues(new Uint8Array(16)), (b) => b.toString(16).padStart(2, '0')).join('');
}

/**
 * One key per distinct request, kept for as long as the form is open: saving the same values again
 * after a failure is a retry, saving different values is a new request.
 */
export function useIdempotencyKey() {
  const last = useRef<{ request: string; key: string }>(undefined);
  return useCallback((request: string) => {
    if (last.current?.request !== request) {
      last.current = { request, key: newKey() };
    }
    return last.current.key;
  }, []);
}
