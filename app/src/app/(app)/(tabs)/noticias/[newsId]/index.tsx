import { useLocalSearchParams, useRouter } from 'expo-router';
import { NewsDetailsScreen } from '@/screens/news/news-details';

export default function NewsDetailsRoute() {
  const router = useRouter();
  const { newsId } = useLocalSearchParams<{ newsId: string }>();
  return (
    <NewsDetailsScreen
      newsId={newsId}
      onEdit={(id) => router.push(`/noticias/${id}/editar`)}
      onDeleted={() => router.back()}
    />
  );
}
