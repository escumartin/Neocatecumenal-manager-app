import { useState } from 'react';
import { RefreshControl, ScrollView, View } from 'react-native';
import { Button } from '@/components/ui/button';
import { StateView } from '@/components/ui/state-view';
import { Text } from '@/components/ui/text';
import { useDeleteNews } from '@/hooks/news/use-delete-news';
import { useNews } from '@/hooks/news/use-news';
import { usePullToRefresh } from '@/hooks/navigation/use-pull-to-refresh';
import { newsText } from '@/i18n/es/news';
import { newsApi } from '@/lib/api';
import type { NewsApi } from '@/lib/api/news-api';
import { authorLabel } from '@/lib/news/author-label';
import { formatNewsMoment } from '@/lib/news/format-date';
import { newsFailureProblem } from '@/lib/news/news-form-rules';
import { DeleteNewsDialog } from './delete-news-dialog';

type Props = {
  newsId: string;
  api?: NewsApi;
  onEdit?: (newsId: string) => void;
  onDeleted?: () => void;
};

export function NewsDetailsScreen({ newsId, api = newsApi, onEdit, onDeleted }: Props) {
  const { status, news, reload } = useNews(newsId, api);
  const { refreshing, onRefresh } = usePullToRefresh(reload);
  const { deleting, removed, remove } = useDeleteNews(api);
  const [confirmingDelete, setConfirmingDelete] = useState(false);
  const [deleteProblem, setDeleteProblem] = useState<string | null>(null);
  const [gone, setGone] = useState(false);

  async function confirmDelete() {
    setDeleteProblem(null);
    try {
      const result = await remove(newsId);
      if (result === null) {
        return;
      }
      if (result.ok) {
        setConfirmingDelete(false);
        onDeleted?.();
      } else if (result.status === 404) {
        setConfirmingDelete(false);
        setGone(true);
      } else {
        setDeleteProblem(newsFailureProblem(result).message);
      }
    } catch {
      setDeleteProblem(newsFailureProblem({ status: 0 }).message);
    }
  }

  if ((status === 'notFound' && !deleting && !removed) || gone) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="error" message={newsText.detail.notFound} />
      </View>
    );
  }

  if (status === 'error') {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView
          kind="error"
          message={newsText.detail.loadError}
          retryLabel={newsText.detail.retry}
          onRetry={() => void reload()}
        />
      </View>
    );
  }

  if (news === null) {
    return (
      <View className="flex-1 bg-background p-4">
        <StateView kind="loading" message={newsText.detail.loading} />
      </View>
    );
  }

  return (
    <>
      <ScrollView
        testID="news-scroll"
        className="flex-1 bg-background"
        contentContainerClassName="gap-4 p-4"
        contentInsetAdjustmentBehavior="automatic"
        refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void onRefresh()} />}
      >
        <Text variant="title">{news.title}</Text>
        <View className="gap-1">
          <Text className="text-muted-foreground">{authorLabel(news.author)}</Text>
          <Text className="text-muted-foreground">{formatNewsMoment(news.publishedAt)}</Text>
          {news.editedAt ? (
            <Text className="text-muted-foreground">{newsText.detail.edited(formatNewsMoment(news.editedAt))}</Text>
          ) : null}
        </View>
        <Text>{news.body}</Text>
        {news.canManage ? (
          <View className="gap-3">
            {onEdit ? (
              <Button accessibilityLabel={newsText.detail.edit} onPress={() => onEdit(news.id)}>
                <Text>{newsText.detail.edit}</Text>
              </Button>
            ) : null}
            <Button
              variant="destructive"
              accessibilityLabel={newsText.detail.delete}
              onPress={() => {
                setDeleteProblem(null);
                setConfirmingDelete(true);
              }}
            >
              <Text>{newsText.detail.delete}</Text>
            </Button>
          </View>
        ) : null}
      </ScrollView>
      {confirmingDelete ? (
        <DeleteNewsDialog
          newsTitle={news.title}
          busy={deleting}
          problem={deleteProblem}
          onConfirm={() => void confirmDelete()}
          onDismiss={() => setConfirmingDelete(false)}
        />
      ) : null}
    </>
  );
}
