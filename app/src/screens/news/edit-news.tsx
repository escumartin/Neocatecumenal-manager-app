import { View } from 'react-native';
import { StateView } from '@/components/ui/state-view';
import { useNews } from '@/hooks/news/use-news';
import { newsText } from '@/i18n/es/news';
import { newsApi } from '@/lib/api';
import type { NewsApi, NewsDetail } from '@/lib/api/news-api';
import { NewsFormScreen } from './news-form';

type Props = {
  newsId: string;
  api?: NewsApi;
  onSaved?: (news: NewsDetail) => void;
};

export function EditNewsScreen({ newsId, api = newsApi, onSaved }: Props) {
  const { status, news, reload } = useNews(newsId, api);

  if (news !== null) {
    return <NewsFormScreen api={api} news={news} onSaved={onSaved} />;
  }

  return (
    <View className="flex-1 bg-background p-4">
      {status === 'notFound' ? (
        <StateView kind="error" message={newsText.detail.notFound} />
      ) : status === 'error' ? (
        <StateView
          kind="error"
          message={newsText.detail.loadError}
          retryLabel={newsText.detail.retry}
          onRetry={() => void reload()}
        />
      ) : (
        <StateView kind="loading" message={newsText.detail.loading} />
      )}
    </View>
  );
}
