import { useLocalSearchParams } from 'expo-router';
import { GroupsScreen } from '@/screens/groups';

export default function GroupsRoute() {
  const { communityId } = useLocalSearchParams<{ communityId?: string }>();
  return <GroupsScreen initialCommunityId={communityId} />;
}
