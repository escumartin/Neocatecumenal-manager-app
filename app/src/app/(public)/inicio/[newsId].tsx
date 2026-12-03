import { useLocalSearchParams } from 'expo-router';
import { NewsDetailsScreen } from '@/screens/news/news-details';

export default function PublicNewsRoute() {
  const { newsId } = useLocalSearchParams<{ newsId: string }>();
  return <NewsDetailsScreen newsId={newsId} />;
}
