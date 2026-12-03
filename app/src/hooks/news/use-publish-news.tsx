import { useCallback } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { newsApi } from '@/lib/api';
import type { CreateNewsInput, NewsApi, NewsResult } from '@/lib/api/news-api';
import { notifyNewsChanged } from '@/lib/news/news-changes';

export function usePublishNews(api: NewsApi = newsApi) {
  const { pending, run } = useSingleFlight();

  const publish = useCallback(
    (input: CreateNewsInput): Promise<NewsResult | null> =>
      run(async () => {
        const result = await api.publish(input);
        if (result.ok) {
          notifyNewsChanged();
        }
        return result;
      }),
    [api, run],
  );

  return { submitting: pending, publish };
}
