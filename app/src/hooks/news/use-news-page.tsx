import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { newsApi } from '@/lib/api';
import type { ListNewsQuery, NewsApi, NewsPageResult, NewsSummary } from '@/lib/api/news-api';
import { subscribeNewsChanges } from '@/lib/news/news-changes';

export type NewsPageStatus = 'loading' | 'ready' | 'error';

type Loaded = { key: string; status: 'ready' | 'error'; items: NewsSummary[]; page: number; total: number };

const PAGE_SIZE = 20;

function failed(key: string): Loaded {
  return { key, status: 'error', items: [], page: 0, total: 0 };
}

function toLoaded(key: string, result: NewsPageResult): Loaded {
  return result.ok
    ? { key, status: 'ready', items: result.page.items, page: result.page.page, total: result.page.totalItems }
    : failed(key);
}

function appendNew(current: NewsSummary[], incoming: NewsSummary[]): NewsSummary[] {
  const known = new Set(current.map((item) => item.id));
  return [...current, ...incoming.filter((item) => !known.has(item.id))];
}

export type NewsFilter = Pick<ListNewsQuery, 'authorKind' | 'authorCommunityId'>;

const NO_FILTER: NewsFilter = {};

export function useNewsPage(api: NewsApi = newsApi, filter: NewsFilter = NO_FILTER) {
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState(false);
  const sequence = useRef(0);
  const { authorKind, authorCommunityId } = filter;
  const key = `${authorKind ?? ''}|${authorCommunityId ?? ''}`;
  const query = useMemo(
    () => ({
      ...(authorKind ? { authorKind } : {}),
      ...(authorCommunityId ? { authorCommunityId } : {}),
    }),
    [authorKind, authorCommunityId],
  );
  const state = loaded !== null && loaded.key === key ? loaded : null;

  useEffect(() => {
    const id = ++sequence.current;
    let active = true;
    api
      .list({ page: 0, size: PAGE_SIZE, ...query })
      .then(
        (result) => toLoaded(key, result),
        () => failed(key),
      )
      .then((next) => {
        if (active && id === sequence.current) {
          setLoaded(next);
        }
      });
    return () => {
      active = false;
    };
  }, [api, query, key]);

  const reload = useCallback(async () => {
    const id = ++sequence.current;
    setLoaded(null);
    setLoadMoreError(false);
    let next = failed(key);
    try {
      next = toLoaded(key, await api.list({ page: 0, size: PAGE_SIZE, ...query }));
    } catch {
      next = failed(key);
    }
    if (id === sequence.current) {
      setLoaded(next);
    }
  }, [api, query, key]);

  useEffect(() => subscribeNewsChanges(() => void reload()), [reload]);

  const loadMore = useCallback(async () => {
    if (state === null) {
      return;
    }
    const id = ++sequence.current;
    setLoadingMore(true);
    setLoadMoreError(false);
    try {
      const result = await api.list({ page: state.page + 1, size: PAGE_SIZE, ...query });
      if (id !== sequence.current) {
        return;
      }
      if (result.ok) {
        setLoaded({
          key,
          status: 'ready',
          items: appendNew(state.items, result.page.items),
          page: result.page.page,
          total: result.page.totalItems,
        });
      } else {
        setLoadMoreError(true);
      }
    } catch {
      if (id === sequence.current) {
        setLoadMoreError(true);
      }
    } finally {
      setLoadingMore(false);
    }
  }, [api, state, query, key]);

  const status: NewsPageStatus = state === null ? 'loading' : state.status;

  return {
    status,
    items: state?.items ?? [],
    hasMore: state !== null && state.status === 'ready' && state.items.length < state.total,
    reload,
    loadMore,
    loadingMore,
    loadMoreError,
  };
}
