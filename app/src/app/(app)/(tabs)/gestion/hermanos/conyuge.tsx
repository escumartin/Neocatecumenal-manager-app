import { useLocalSearchParams, useRouter } from 'expo-router';
import { MemberMarriage } from '@/screens/members/marriage';

export default function MarriageMemberRoute() {
  const router = useRouter();
  const { memberId } = useLocalSearchParams<{ memberId: string }>();
  return <MemberMarriage memberId={memberId} onRegistered={() => router.back()} />;
}
