import { useRouter } from 'expo-router';
import { ManagementMenu } from '@/screens/management';

export default function ManagementRoute() {
  const router = useRouter();
  return (
    <ManagementMenu
      onOpenUsers={() => router.push('/gestion/usuarios')}
      onOpenRooms={() => router.push('/gestion/salones')}
      onOpenVenues={() => router.push('/gestion/lugares')}
      onOpenCommunities={() => router.push('/gestion/comunidades')}
      onOpenMembers={() => router.push('/gestion/hermanos')}
      onOpenBookings={() => router.push('/gestion/reservas')}
    />
  );
}
