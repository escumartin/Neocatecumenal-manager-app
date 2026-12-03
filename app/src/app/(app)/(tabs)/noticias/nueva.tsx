import { useRouter } from 'expo-router';
import { NewsFormScreen } from '@/screens/news/news-form';

export default function CreateNewsRoute() {
  const router = useRouter();
  return (
    <NewsFormScreen
      onSaved={(news) => {
        router.dismiss();
        router.push(`/noticias/${news.id}`);
      }}
    />
  );
}
