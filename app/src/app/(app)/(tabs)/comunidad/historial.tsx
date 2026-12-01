import { useLocalSearchParams, useRouter } from 'expo-router';
import { HistoryScreen } from '@/screens/groups/history';

export default function HistoryRoute() {
  const { communityId } = useLocalSearchParams<{ communityId?: string }>();
  const router = useRouter();
  return <HistoryScreen communityId={communityId} onBackToGroups={() => router.back()} />;
}
