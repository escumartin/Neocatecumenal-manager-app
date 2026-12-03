import { useCallback, useEffect, useState } from 'react';
import { newsApi } from '@/lib/api';
import type { NewsApi, NewsDetail, NewsResult } from '@/lib/api/news-api';
import { subscribeNewsChanges } from '@/lib/news/news-changes';

export type NewsStatus = 'loading' | 'ready' | 'notFound' | 'error';

type State = { status: NewsStatus; news: NewsDetail | null };

const FAILED: State = { status: 'error', news: null };

function toState(result: NewsResult): State {
  if (result.ok) {
    return { status: 'ready', news: result.news };
  }
  return result.status === 404 ? { status: 'notFound', news: null } : FAILED;
}

export function useNews(newsId: string, api: NewsApi = newsApi) {
  const [state, setState] = useState<State>({ status: 'loading', news: null });

  useEffect(() => {
    let active = true;
    api
      .get(newsId)
      .then(toState, () => FAILED)
      .then((next) => {
        if (active) {
          setState(next);
        }
      });
    return () => {
      active = false;
    };
  }, [api, newsId]);

  const reload = useCallback(async () => {
    setState((current) => ({ ...current, status: 'loading' }));
    try {
      setState(toState(await api.get(newsId)));
    } catch {
      setState(FAILED);
    }
  }, [api, newsId]);

  useEffect(() => subscribeNewsChanges(() => void reload()), [reload]);

  return { status: state.status, news: state.news, reload };
}
