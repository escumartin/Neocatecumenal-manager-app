import { useCallback, useEffect, useRef, useState } from 'react';
import { eventsApi } from '@/lib/api';
import type { AgendaEvent, EventPageResult, EventsApi } from '@/lib/api/events-api';

export type UpcomingEventsStatus = 'idle' | 'loading' | 'ready' | 'error';

type Loaded = { status: 'ready' | 'error'; events: AgendaEvent[]; page: number; total: number };
type State = Loaded & { key: string };

const PAGE_SIZE = 100;
const FAILED: Loaded = { status: 'error', events: [], page: 0, total: 0 };

type Options = { enabled?: boolean; communityId?: string | null };

function toLoaded(result: EventPageResult): Loaded {
  return result.ok
    ? { status: 'ready', events: result.page.items, page: result.page.page, total: result.page.totalItems }
    : FAILED;
}

export function useUpcomingEvents(api: EventsApi = eventsApi, { enabled = true, communityId = null }: Options = {}) {
  const key = communityId ?? '';
  const [state, setState] = useState<State | null>(null);
  const [reloading, setReloading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreError, setLoadMoreError] = useState(false);
  const sequence = useRef(0);

  const query = useCallback(
    (page: number) => ({ ...(communityId ? { communityId } : {}), page, size: PAGE_SIZE }),
    [communityId],
  );

  useEffect(() => {
    if (!enabled) {
      return;
    }
    const id = ++sequence.current;
    let active = true;
    api
      .list(query(0))
      .then(toLoaded, () => FAILED)
      .then((next) => {
        if (active && id === sequence.current) {
          setState({ ...next, key });
        }
      });
    return () => {
      active = false;
    };
  }, [api, enabled, query, key]);

  const reload = useCallback(async () => {
    const id = ++sequence.current;
    setReloading(true);
    setLoadMoreError(false);
    let next = FAILED;
    try {
      next = toLoaded(await api.list(query(0)));
    } catch {
      next = FAILED;
    }
    if (id === sequence.current) {
      setState({ ...next, key });
    }
    setReloading(false);
  }, [api, query, key]);

  const refresh = useCallback(async () => {
    if (!enabled) {
      return;
    }
    const id = ++sequence.current;
    try {
      const result = await api.list(query(0));
      if (result.ok && id === sequence.current) {
        setState({ ...toLoaded(result), key });
      }
    } catch {
      return;
    }
  }, [api, enabled, query, key]);

  const current = enabled && state?.key === key ? state : null;

  const loadMore = useCallback(async () => {
    if (current === null) {
      return;
    }
    const id = ++sequence.current;
    setLoadingMore(true);
    setLoadMoreError(false);
    try {
      const result = await api.list(query(current.page + 1));
      if (id !== sequence.current) {
        return;
      }
      if (result.ok) {
        setState({
          status: 'ready',
          events: [...current.events, ...result.page.items],
          page: result.page.page,
          total: result.page.totalItems,
          key,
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
  }, [api, query, current, key]);

  const status: UpcomingEventsStatus = !enabled ? 'idle' : reloading || current === null ? 'loading' : current.status;

  return {
    status,
    events: current?.events ?? [],
    hasMore: current !== null && current.status === 'ready' && current.events.length < current.total,
    reload,
    refresh,
    loadMore,
    loadingMore,
    loadMoreError,
  };
}
