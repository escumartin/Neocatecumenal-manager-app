import { useRouter } from 'expo-router';
import { NewsTabScreen } from '@/screens/news/news-tab';

export default function NewsRoute() {
  const router = useRouter();
  return (
    <NewsTabScreen
      onOpen={(newsId) => router.push(`/noticias/${newsId}`)}
      onCreate={() => router.push('/noticias/nueva')}
    />
  );
}
