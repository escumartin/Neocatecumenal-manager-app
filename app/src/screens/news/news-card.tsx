import { ListRow } from '@/components/ui/list-row';
import { Text } from '@/components/ui/text';
import { newsText } from '@/i18n/es/news';
import type { NewsSummary } from '@/lib/api/news-api';
import { authorLabel } from '@/lib/news/author-label';
import { formatNewsMoment } from '@/lib/news/format-date';

type Props = {
  news: NewsSummary;
  onPress?: (newsId: string) => void;
};

export function NewsCard({ news, onPress }: Props) {
  const author = authorLabel(news.author);
  const published = formatNewsMoment(news.publishedAt);
  return (
    <ListRow
      position="only"
      title={news.title}
      accessibilityLabel={newsText.list.rowLabel({
        title: news.title,
        author,
        published,
        edited: news.editedAt !== undefined,
        excerpt: news.excerpt,
      })}
      onPress={onPress ? () => onPress(news.id) : undefined}
    >
      <Text className="text-muted-foreground">{author}</Text>
      <Text className="text-muted-foreground">{published}</Text>
      {news.editedAt ? <Text className="text-muted-foreground">{newsText.card.edited}</Text> : null}
      <Text>{news.excerpt}</Text>
    </ListRow>
  );
}
