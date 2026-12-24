import { useCallback, useEffect, useState } from 'react';
import { listDucks, type DuckPage, type SortDirection } from '../../api/ducks';

/**
 * Loads one page of ducks. A newer request aborts the previous one, so a slow response can never
 * overwrite fresher data. `refresh` reloads after a change while the current rows stay visible.
 */
export function useDucks(page: number, size: number, direction: SortDirection) {
  const [data, setData] = useState<DuckPage>();
  const [error, setError] = useState<string>();
  const [loading, setLoading] = useState(true);
  const [revision, setRevision] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    listDucks(page, size, direction, controller.signal)
      .then((result) => {
        if (controller.signal.aborted) return;
        setData(result);
        setError(undefined);
        setLoading(false);
      })
      .catch((failure: Error) => {
        if (controller.signal.aborted) return;
        setError(failure.message);
        setLoading(false);
      });
    return () => controller.abort();
  }, [page, size, direction, revision]);

  const refresh = useCallback(() => setRevision((current) => current + 1), []);

  return { data, error, loading, refresh };
}
