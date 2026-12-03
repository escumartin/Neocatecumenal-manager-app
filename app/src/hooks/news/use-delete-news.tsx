import { useCallback, useState } from 'react';
import { useSingleFlight } from '@/hooks/use-single-flight';
import { newsApi } from '@/lib/api';
import type { NewsApi, NewsDeletionResult } from '@/lib/api/news-api';
import { notifyNewsChanged } from '@/lib/news/news-changes';

export function useDeleteNews(api: NewsApi = newsApi) {
  const { pending, run } = useSingleFlight();
  const [removed, setRemoved] = useState(false);

  const remove = useCallback(
    (newsId: string): Promise<NewsDeletionResult | null> =>
      run(async () => {
        const result = await api.remove(newsId);
        if (result.ok || result.status === 404) {
          setRemoved(true);
          notifyNewsChanged();
        }
        return result;
      }),
    [api, run],
  );

  return { deleting: pending, removed, remove };
}
