import { useLocalSearchParams, useRouter } from 'expo-router';
import { EditNewsScreen } from '@/screens/news/edit-news';

export default function EditNewsRoute() {
  const router = useRouter();
  const { newsId } = useLocalSearchParams<{ newsId: string }>();
  return <EditNewsScreen newsId={newsId} onSaved={() => router.back()} />;
}
