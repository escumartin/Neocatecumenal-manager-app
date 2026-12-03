import { useCallback } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { newsApi } from '@/lib/api';
import type { NewsApi, NewsResult, UpdateNewsInput } from '@/lib/api/news-api';
import { notifyNewsChanged } from '@/lib/news/news-changes';

export function useUpdateNews(api: NewsApi = newsApi) {
  const { pending, run } = useSingleFlight();

  const update = useCallback(
    (newsId: string, input: UpdateNewsInput): Promise<NewsResult | null> =>
      run(async () => {
        const result = await api.update(newsId, input);
        if (result.ok) {
          notifyNewsChanged();
        }
        return result;
      }),
    [api, run],
  );

  return { submitting: pending, update };
}
