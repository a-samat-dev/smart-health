import { useCallback, useEffect, useState } from 'react';

const byId = (item) => item.id;

/**
 * Pages through a list with "Load more". load(page) fetches one page; the list starts over when
 * load changes. Also returns helpers that keep the loaded items in step after an add, edit or delete;
 * idOf tells items apart, such as by userId for doctors.
 */
export function usePagedList(load, idOf = byId) {
  const [items, setItems] = useState(null);
  const [page, setPage] = useState(null);
  const [error, setError] = useState(null);
  const [loadingMore, setLoadingMore] = useState(false);

  useEffect(() => {
    let current = true;
    setItems(null);
    setError(null);
    load(0)
      .then((loaded) => {
        if (current) {
          setItems(loaded.items);
          setPage(loaded);
        }
      })
      .catch((loadError) => current && setError(loadError));
    return () => {
      current = false;
    };
  }, [load]);

  const loadMore = useCallback(async () => {
    setLoadingMore(true);
    try {
      const loaded = await load(page.page + 1);
      // Skips items that moved to the next page because new items were added meanwhile.
      setItems((existing) => [...existing, ...loaded.items.filter((item) => !existing.some((e) => idOf(e) === idOf(item)))]);
      setPage(loaded);
    } catch (loadError) {
      setError(loadError);
    } finally {
      setLoadingMore(false);
    }
  }, [load, page, idOf]);

  const added = (item) => {
    setItems((existing) => [item, ...existing]);
    setPage((existing) => ({ ...existing, totalItems: existing.totalItems + 1 }));
  };
  const changed = (item) => setItems((existing) => existing.map((other) => (idOf(other) === idOf(item) ? item : other)));
  const removed = (id) => {
    setItems((existing) => existing.filter((item) => idOf(item) !== id));
    setPage((existing) => ({ ...existing, totalItems: existing.totalItems - 1 }));
  };

  return {
    items,
    totalItems: page?.totalItems ?? 0,
    hasMore: Boolean(page) && page.page + 1 < page.totalPages,
    error,
    loadingMore,
    loadMore,
    added,
    changed,
    removed,
  };
}
