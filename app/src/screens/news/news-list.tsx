import type { ReactElement } from 'react';
import { FlatList, RefreshControl, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useNewsPage, type NewsFilter } from '@/hooks/news/use-news-page';
import { usePullToRefresh } from '@/hooks/navigation/use-pull-to-refresh';
import { newsText } from '@/i18n/es/news';
import { newsApi } from '@/lib/api';
import type { NewsApi } from '@/lib/api/news-api';
import { NewsCard } from './news-card';

type Props = {
  api?: NewsApi;
  onOpen?: (newsId: string) => void;
  header?: ReactElement;
  filter?: NewsFilter;
};

export function NewsListScreen({ api = newsApi, onOpen, header, filter }: Props) {
  const { status, items, hasMore, reload, loadMore, loadingMore, loadMoreError } = useNewsPage(api, filter);
  const { refreshing, onRefresh } = usePullToRefresh(reload);

  const listHeader = (
    <View className="gap-4">
      {header}
      {status === 'loading' && !refreshing ? <StateView kind="loading" message={newsText.list.loading} /> : null}
      {status === 'error' ? (
        <StateView
          kind="error"
          message={newsText.list.loadError}
          retryLabel={newsText.list.retry}
          onRetry={() => void reload()}
        />
      ) : null}
    </View>
  );

  const empty =
    status === 'ready' ? <StateView kind="empty" icon="newspaper" message={newsText.list.empty} /> : undefined;

  const footer = loadingMore ? (
    <StateView kind="loading" message={newsText.list.loadingMore} />
  ) : loadMoreError ? (
    <StateView
      kind="error"
      message={newsText.list.loadMoreError}
      retryLabel={newsText.list.retry}
      onRetry={() => void loadMore()}
    />
  ) : hasMore ? (
    <Button variant="outline" accessibilityLabel={newsText.list.loadMore} onPress={() => void loadMore()}>
      <Text>{newsText.list.loadMore}</Text>
    </Button>
  ) : undefined;

  return (
    <FlatList
      testID="news-list"
      className="flex-1 bg-background"
      contentContainerClassName="gap-4 p-4"
      contentInsetAdjustmentBehavior="automatic"
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void onRefresh()} />}
      data={items}
      keyExtractor={(news) => news.id}
      ListHeaderComponent={listHeader}
      ListEmptyComponent={empty}
      ListFooterComponent={footer}
      renderItem={({ item }) => <NewsCard news={item} onPress={onOpen} />}
    />
  );
}
