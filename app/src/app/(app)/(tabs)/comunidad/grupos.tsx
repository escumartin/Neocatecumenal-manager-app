import { useLocalSearchParams, useRouter } from 'expo-router';
import { GroupsScreen } from '@/screens/groups';

export default function GroupsRoute() {
  const router = useRouter();
  const { communityId } = useLocalSearchParams<{ communityId?: string }>();
  return (
    <GroupsScreen
      initialCommunityId={communityId}
      onOpenHistory={(chosen) =>
        router.push({ pathname: '/comunidad/historial', params: chosen ? { communityId: chosen } : {} })
      }
    />
  );
}
